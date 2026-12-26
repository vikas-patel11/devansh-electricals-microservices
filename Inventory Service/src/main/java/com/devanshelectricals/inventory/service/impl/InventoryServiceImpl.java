package com.devanshelectricals.inventory.service.impl;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.inventory.dto.request.StockAdjustmentRequest;
import com.devanshelectricals.inventory.dto.request.StockInRequest;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.response.InventoryResponse;
import com.devanshelectricals.inventory.dto.response.InventorySummaryResponse;
import com.devanshelectricals.inventory.dto.response.StockMovementResponse;
import com.devanshelectricals.inventory.entity.InventoryItem;
import com.devanshelectricals.inventory.entity.StockMovement;
import com.devanshelectricals.inventory.enums.StockMovementType;
import com.devanshelectricals.inventory.exception.StockReservationException;
import com.devanshelectricals.inventory.repository.InventoryItemRepository;
import com.devanshelectricals.inventory.repository.StockMovementRepository;
import com.devanshelectricals.inventory.service.InventoryService;
import com.devanshelectricals.inventory.sales.SaleRecorder;
import com.devanshelectricals.kafka.event.OrderLineItem;
import com.devanshelectricals.kafka.event.ProductCatalogEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class InventoryServiceImpl implements InventoryService {

    private final InventoryItemRepository items;
    private final StockMovementRepository movements;
    private final SaleRecorder saleRecorder;

    @Override
    @Transactional(readOnly = true)
    public InventoryResponse getByVariantId(Long variantId) {
        return toResponse(find(variantId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryResponse> listLowStock() {
        return items.findLowStockItems().stream().map(this::toResponse).toList();
    }

    @Override
    public InventoryResponse ensureTracked(ProductCatalogEvent e) {
        InventoryItem item = items.findByVariantId(e.variantId()).orElse(null);
        if (item == null) {
            item = InventoryItem.builder()
                    .variantId(e.variantId())
                    .productId(e.productId())
                    .sku(e.sku())
                    .availableQuantity(0)
                    .reservedQuantity(0)
                    .active(true)
                    .build();
            log.info("Inventory record created for new variant: variantId={}, sku={}", e.variantId(), e.sku());
        }
        // Idempotent refresh of the catalog snapshot (event redelivery, UPDATED after
        // CREATED, or an admin resync). Older events carry nulls for the newer fields,
        // so only overwrite what the event actually provides.
        item.setSku(e.sku());
        item.setProductId(e.productId());
        if (e.productName() != null) item.setProductName(e.productName());
        if (e.brandName() != null) item.setBrandName(e.brandName());
        if (e.categoryName() != null) item.setCategoryName(e.categoryName());
        if (e.variantLabel() != null) item.setVariantLabel(e.variantLabel());
        if (e.sellingPrice() != null) item.setSellingPrice(e.sellingPrice());
        else if (e.price() != null && item.getSellingPrice() == null) item.setSellingPrice(e.price());
        if (e.gstPercentage() != null) item.setGstPercentage(e.gstPercentage());
        return toResponse(items.save(item));
    }

    @Override
    public InventoryResponse markActive(Long variantId, boolean active) {
        InventoryItem item = find(variantId);
        item.setActive(active);
        log.info("Inventory variantId={} marked active={}", variantId, active);
        return toResponse(item);
    }

    @Override
    public InventoryResponse stockIn(StockInRequest request) {
        int updated = items.addStock(request.getVariantId(), request.getQuantity());
        if (updated == 0) {
            throw new ResourceNotFoundException("Inventory", "variantId", request.getVariantId());
        }
        recordMovement(request.getVariantId(), StockMovementType.STOCK_IN, request.getQuantity(), null, request.getNote());
        log.info("Stock in: variantId={}, qty={}", request.getVariantId(), request.getQuantity());
        return toResponse(find(request.getVariantId()));
    }

    @Override
    public InventoryResponse adjustStock(StockAdjustmentRequest request) {
        int delta = request.getDelta();
        if (delta == 0) {
            throw new BadRequestException("Adjustment delta cannot be zero");
        }
        int updated = delta > 0
                ? items.addStock(request.getVariantId(), delta)
                : items.removeStock(request.getVariantId(), -delta);

        if (updated == 0) {
            throw delta > 0
                    ? new ResourceNotFoundException("Inventory", "variantId", request.getVariantId())
                    : new ConflictException("Cannot reduce stock below zero for variant " + request.getVariantId());
        }
        recordMovement(request.getVariantId(),
                delta > 0 ? StockMovementType.ADJUSTMENT_INCREASE : StockMovementType.ADJUSTMENT_DECREASE,
                Math.abs(delta), null, request.getNote());
        log.info("Stock adjusted: variantId={}, delta={}", request.getVariantId(), delta);
        return toResponse(find(request.getVariantId()));
    }

    @Override
    public void reserveForOrder(Long orderId, List<OrderLineItem> lineItems) {
        List<Long> failed = new ArrayList<>();
        List<OrderLineItem> succeeded = new ArrayList<>();
        for (OrderLineItem line : lineItems) {
            int updated = items.reserve(line.variantId(), line.quantity());
            if (updated == 0) {
                failed.add(line.variantId());
            } else {
                succeeded.add(line);
            }
        }
        if (!failed.isEmpty()) {
            // Throwing here rolls back the whole method, including the reserve()
            // UPDATEs for `succeeded` above — they're all part of this one
            // uncommitted transaction, so nothing needs manual compensation.
            throw new StockReservationException(orderId, failed);
        }
        for (OrderLineItem line : succeeded) {
            // Keep the price the customer is paying on the reservation; it becomes
            // the sale amount in the sales ledger when the order is confirmed.
            movements.save(StockMovement.builder()
                    .variantId(line.variantId())
                    .type(StockMovementType.RESERVED)
                    .quantity(line.quantity())
                    .referenceOrderId(orderId)
                    .note("Reserved for order " + orderId)
                    .unitPrice(line.unitPrice())
                    .gstPercentage(line.gstPercentage())
                    .build());
        }
        log.info("Stock reserved for orderId={}: {} line(s)", orderId, lineItems.size());
    }

    @Override
    public void releaseReservation(Long orderId, String reason) {
        List<StockMovement> reserved = reservedMovementsFor(orderId);
        if (reserved.isEmpty() || hasMovement(orderId, StockMovementType.RESERVATION_RELEASED)) {
            log.debug("Release skipped for orderId={} (nothing reserved or already released)", orderId);
            return;
        }
        if (hasMovement(orderId, StockMovementType.RESERVATION_CONFIRMED)) {
            // Paid order cancelled before dispatch: its units were already
            // deducted, so put them back on the shelf (once).
            if (hasMovement(orderId, StockMovementType.CANCELLATION_RESTOCK)) {
                log.debug("Restock skipped for orderId={} (already restocked)", orderId);
                return;
            }
            for (StockMovement m : reserved) {
                items.addStock(m.getVariantId(), m.getQuantity());
                recordMovement(m.getVariantId(), StockMovementType.CANCELLATION_RESTOCK, m.getQuantity(), orderId, reason);
            }
            saleRecorder.reverseOnline(orderId);
            log.info("Stock restocked for cancelled confirmed orderId={}: reason={}", orderId, reason);
            return;
        }
        for (StockMovement m : reserved) {
            items.release(m.getVariantId(), m.getQuantity());
            recordMovement(m.getVariantId(), StockMovementType.RESERVATION_RELEASED, m.getQuantity(), orderId, reason);
        }
        log.info("Stock released for orderId={}: reason={}", orderId, reason);
    }

    @Override
    public void confirmReservation(Long orderId) {
        List<StockMovement> reserved = reservedMovementsFor(orderId);
        if (reserved.isEmpty() || alreadyResolved(orderId)) {
            log.debug("Confirm skipped for orderId={} (nothing reserved or already resolved)", orderId);
            return;
        }
        for (StockMovement m : reserved) {
            items.confirmDeduction(m.getVariantId(), m.getQuantity());
            recordMovement(m.getVariantId(), StockMovementType.RESERVATION_CONFIRMED, m.getQuantity(), orderId,
                    "Order " + orderId + " confirmed");
        }
        saleRecorder.recordOnline(orderId, reserved);
        log.info("Stock reservation confirmed (deducted) for orderId={}", orderId);
    }

    // ───────────────────────────────────────────────────────────── admin views

    private static final Set<String> FILTERS = Set.of("ALL", "IN_STOCK", "LOW", "OUT", "INACTIVE");

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<InventoryResponse> search(String search, String category, String brand, String product,
                                                    Long variantId, String filter, int page, int size) {
        String f = filter == null ? "ALL" : filter.trim().toUpperCase(Locale.ROOT);
        if (!FILTERS.contains(f)) {
            throw new BadRequestException("Unknown filter '" + filter + "'. Use one of " + FILTERS);
        }
        String raw = search == null ? "" : search.trim();
        String pattern = raw.isEmpty() ? "%" : "%" + escapeLike(raw.toLowerCase(Locale.ROOT)) + "%";
        Page<InventoryItem> result = items.search(pattern, raw, exactPattern(category), exactPattern(brand), exactPattern(product), variantId, f,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "availableQuantity").and(Sort.by("sku"))));
        return toPaged(result.map(this::toResponse));
    }

    private static String exactPattern(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? "%" : escapeLike(normalized);
    }

    private static String containsPattern(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? "%" : "%" + escapeLike(normalized) + "%";
    }

    @Override
    @Transactional(readOnly = true)
    public InventorySummaryResponse summary() {
        Object[] row = items.summaryRow().stream().findFirst().orElse(new Object[6]);
        long total = asLong(row[0]);
        long inactive = asLong(row[1]);
        long out = asLong(row[2]);
        long low = asLong(row[3]);
        return InventorySummaryResponse.builder()
                .trackedVariants(total)
                .inactive(inactive)
                .outOfStock(out)
                .lowStock(low)
                .inStock(Math.max(0, total - inactive - out - low))
                .unitsAvailable(asLong(row[4]))
                .unitsReserved(asLong(row[5]))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<StockMovementResponse> movements(Long variantId, int page, int size) {
        find(variantId); // 404 for an unknown variant rather than an empty history
        return toPaged(movements.findByVariantIdOrderByCreatedAtDesc(variantId, PageRequest.of(page, size))
                .map(this::toMovementResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<StockMovementResponse> recentMovements(int page, int size) {
        return toPaged(movements.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size)).map(this::toMovementResponse));
    }

    @Override
    public InventoryResponse updateThreshold(Long variantId, int lowStockThreshold) {
        InventoryItem item = find(variantId);
        item.setLowStockThreshold(lowStockThreshold);
        log.info("Low-stock threshold for variantId={} set to {}", variantId, lowStockThreshold);
        return toResponse(items.saveAndFlush(item));
    }

    @Override
    public InventoryResponse updateDetails(Long variantId, String hsnCode) {
        InventoryItem item = find(variantId);
        item.setHsnCode(hsnCode == null || hsnCode.isBlank() ? null : hsnCode.trim());
        return toResponse(items.saveAndFlush(item));
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private boolean hasMovement(Long orderId, StockMovementType type) {
        return movements.existsByReferenceOrderIdAndType(orderId, type);
    }

    private static long asLong(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static String escapeLike(String s) {
        // Treat the admin's text literally: % and _ are LIKE wildcards. (H2/Postgres default escape is '\'.)
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static <T> PagedResponse<T> toPaged(Page<T> p) {
        return PagedResponse.<T>builder()
                .content(p.getContent())
                .pageNo(p.getNumber())
                .pageSize(p.getSize())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .last(p.isLast())
                .build();
    }

    private StockMovementResponse toMovementResponse(StockMovement m) {
        return StockMovementResponse.builder()
                .id(m.getId())
                .variantId(m.getVariantId())
                .type(m.getType().name())
                .quantity(m.getQuantity())
                .referenceOrderId(m.getReferenceOrderId())
                .note(m.getNote())
                .createdAt(m.getCreatedAt())
                .build();
    }

    private List<StockMovement> reservedMovementsFor(Long orderId) {
        return movements.findByReferenceOrderIdAndType(orderId, StockMovementType.RESERVED);
    }

    private boolean alreadyResolved(Long orderId) {
        return movements.existsByReferenceOrderIdAndTypeIn(orderId,
                List.of(StockMovementType.RESERVATION_RELEASED, StockMovementType.RESERVATION_CONFIRMED));
    }

    private InventoryItem find(Long variantId) {
        return items.findByVariantId(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory", "variantId", variantId));
    }

    private void recordMovement(Long variantId, StockMovementType type, int qty, Long orderId, String note) {
        movements.save(StockMovement.builder()
                .variantId(variantId)
                .type(type)
                .quantity(qty)
                .referenceOrderId(orderId)
                .note(note)
                .build());
    }

    private InventoryResponse toResponse(InventoryItem item) {
        return InventoryResponse.builder()
                .variantId(item.getVariantId())
                .productId(item.getProductId())
                .sku(item.getSku())
                .productName(item.getProductName())
                .brandName(item.getBrandName())
                .categoryName(item.getCategoryName())
                .variantLabel(item.getVariantLabel())
                .sellingPrice(item.getSellingPrice())
                .gstPercentage(item.getGstPercentage())
                .hsnCode(item.getHsnCode())
                .averageCost(item.getAverageCost())
                .lastPurchaseCost(item.getLastPurchaseCost())
                .availableQuantity(item.getAvailableQuantity())
                .reservedQuantity(item.getReservedQuantity())
                .totalQuantity(item.totalQuantity())
                .lowStockThreshold(item.getLowStockThreshold())
                .lowStock(item.isLowStock())
                .active(item.isActive())
                .updatedAt(item.getUpdatedAt())
                .build();
    }
}
