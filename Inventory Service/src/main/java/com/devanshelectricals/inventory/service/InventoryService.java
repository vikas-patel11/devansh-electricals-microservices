package com.devanshelectricals.inventory.service;

import com.devanshelectricals.inventory.dto.request.StockAdjustmentRequest;
import com.devanshelectricals.inventory.dto.request.StockInRequest;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.response.InventoryResponse;
import com.devanshelectricals.inventory.dto.response.InventorySummaryResponse;
import com.devanshelectricals.inventory.dto.response.StockMovementResponse;
import com.devanshelectricals.kafka.event.OrderLineItem;
import com.devanshelectricals.kafka.event.ProductCatalogEvent;

import java.util.List;

public interface InventoryService {

    InventoryResponse getByVariantId(Long variantId);

    List<InventoryResponse> listLowStock();

    /** Admin stock list with catalog and stock-status filters. */
    PagedResponse<InventoryResponse> search(String search, String category, String brand, String product,
                                            Long variantId, String filter, int page, int size);

    InventorySummaryResponse summary();

    /** Movement history for one variant, newest first. */
    PagedResponse<StockMovementResponse> movements(Long variantId, int page, int size);

    /** Recent movements across all variants, newest first. */
    PagedResponse<StockMovementResponse> recentMovements(int page, int size);

    InventoryResponse updateThreshold(Long variantId, int lowStockThreshold);

    /** Shop-side details the catalog doesn't carry (HSN code for GST invoices). */
    InventoryResponse updateDetails(Long variantId, String hsnCode);

    /** Idempotent: creates the row with zero stock if the variant isn't already tracked. */
    InventoryResponse ensureTracked(ProductCatalogEvent event);

    InventoryResponse markActive(Long variantId, boolean active);

    InventoryResponse stockIn(StockInRequest request);

    InventoryResponse adjustStock(StockAdjustmentRequest request);

    /**
     * All-or-nothing: either every line is reserved, or
     * {@link com.devanshelectricals.inventory.exception.StockReservationException}
     * is thrown and nothing is reserved (the partial reserves already applied
     * within this same transaction are rolled back automatically).
     */
    void reserveForOrder(Long orderId, List<OrderLineItem> items);

    /**
     * Returns an order's stock to available. Idempotent per orderId. If the
     * reservation was already confirmed (order paid, then cancelled before
     * dispatch), the deducted units are restocked instead.
     */
    void releaseReservation(Long orderId, String reason);

    /** Permanently deducts previously reserved stock (order paid and confirmed). Idempotent per orderId. */
    void confirmReservation(Long orderId);
}
