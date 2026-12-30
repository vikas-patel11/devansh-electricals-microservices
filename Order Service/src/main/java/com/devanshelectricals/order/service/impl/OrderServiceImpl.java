package com.devanshelectricals.order.service.impl;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.OrderStatus;
import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.kafka.event.OrderCreatedEvent;
import com.devanshelectricals.kafka.event.OrderLineItem;
import com.devanshelectricals.kafka.event.RefundRequestedEvent;
import com.devanshelectricals.kafka.event.StockReleaseRequestedEvent;
import com.devanshelectricals.kafka.event.StockReservationRequestedEvent;
import com.devanshelectricals.order.client.*;
import com.devanshelectricals.order.dto.request.CancelOrderRequest;
import com.devanshelectricals.order.dto.request.CheckoutRequest;
import com.devanshelectricals.order.dto.response.AddressResponse;
import com.devanshelectricals.order.dto.response.OrderItemResponse;
import com.devanshelectricals.order.dto.response.OrderResponse;
import com.devanshelectricals.order.dto.response.OrderSummaryResponse;
import com.devanshelectricals.order.entity.AddressSnapshot;
import com.devanshelectricals.order.entity.IdempotencyKey;
import com.devanshelectricals.order.entity.Order;
import com.devanshelectricals.order.entity.OrderItem;
import com.devanshelectricals.order.event.OutboxService;
import com.devanshelectricals.order.repository.IdempotencyKeyRepository;
import com.devanshelectricals.order.repository.OrderRepository;
import com.devanshelectricals.order.saga.OrderStateMachine;
import com.devanshelectricals.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class OrderServiceImpl implements OrderService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final DateTimeFormatter ORDER_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final OrderRepository orders;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final CartServiceClient cartClient;
    private final ProductServiceClient productClient;
    private final InventoryServiceClient inventoryClient;
    private final UserServiceClient userClient;
    private final OutboxService outbox;
    private final OrderStateMachine stateMachine;

    @Override
    public OrderResponse checkout(Long userId, String bearerToken, CheckoutRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<IdempotencyKey> existing = idempotencyKeys.findByKeyAndUserId(idempotencyKey, userId);
            if (existing.isPresent() && existing.get().getOrderId() != null) {
                log.info("Checkout idempotency hit: key={}, existing orderId={}", idempotencyKey, existing.get().getOrderId());
                return toResponse(order(existing.get().getOrderId(), userId));
            }
        }

        String paymentReference = request.getPaymentReference() == null || request.getPaymentReference().isBlank()
                ? null : request.getPaymentReference().trim();
        PaymentMethod paymentMethod = request.getPaymentMethod() != null ? request.getPaymentMethod()
                : paymentReference != null ? PaymentMethod.UPI : PaymentMethod.COD;
        if (paymentMethod == PaymentMethod.UPI && paymentReference == null) {
            throw new BadRequestException("Enter the UPI transaction ID, or choose cash on delivery.");
        }

        CartSnapshot cart = cartClient.getCurrentCart(bearerToken);
        if (cart.items() == null || cart.items().isEmpty()) {
            throw new BadRequestException("Your cart is empty.");
        }

        List<OrderItem> items = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal gstTotal = BigDecimal.ZERO;

        for (CartLineSnapshot line : cart.items()) {
            VariantSnapshot variant = productClient.getVariant(line.variantId())
                    .orElseThrow(() -> new BadRequestException("Product variant " + line.variantId() + " is no longer available."));
            if (!variant.isActive()) {
                throw new BadRequestException("Product variant " + variant.sku() + " is no longer available.");
            }
            // Friendly pre-check so the customer hears "out of stock" before paying, not after.
            // The atomic reservation in the order saga remains the real guarantee.
            InventoryServiceClient.Stock stock = inventoryClient.available(line.variantId());
            if (stock.status() == InventoryServiceClient.Stock.Status.UNAVAILABLE) {
                throw new ConflictException("We can't check stock right now. Please try again in a minute.");
            }
            if (stock.available() < line.quantity()) {
                String name = variant.productName() != null ? variant.productName() : variant.sku();
                throw new ConflictException(stock.available() <= 0
                        ? name + " is out of stock. Remove it from your cart to continue."
                        : "Only " + stock.available() + " of " + name + " in stock. Reduce the quantity in your cart to continue.");
            }

            BigDecimal unitPrice = variant.effectiveUnitPrice();
            BigDecimal gstPct = variant.gstPercentage() != null ? variant.gstPercentage() : BigDecimal.ZERO;
            BigDecimal lineSubtotal = unitPrice.multiply(BigDecimal.valueOf(line.quantity())).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineGst = lineSubtotal.multiply(gstPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineSubtotal.add(lineGst);

            items.add(OrderItem.builder()
                    .variantId(variant.id())
                    .sku(variant.sku())
                    .productName(variant.productName())
                    .brandName(variant.brandName())
                    .quantity(line.quantity())
                    .unitPrice(unitPrice)
                    .gstPercentage(gstPct)
                    .lineSubtotal(lineSubtotal)
                    .lineGstAmount(lineGst)
                    .lineTotal(lineTotal)
                    .build());

            subtotal = subtotal.add(lineSubtotal);
            gstTotal = gstTotal.add(lineGst);
        }

        // No shipping-charge or coupon/discount engine in this phase — both are
        // tracked as real columns (and already surfaced in the API) so Shipping
        // Service and a future promotions feature can populate them without a
        // schema change.
        BigDecimal shippingCharge = BigDecimal.ZERO;
        BigDecimal discountAmount = BigDecimal.ZERO;
        BigDecimal totalAmount = subtotal.add(gstTotal).add(shippingCharge).subtract(discountAmount);
        if (request.getExpectedTotal() != null && request.getExpectedTotal().compareTo(totalAmount) != 0) {
            throw new ConflictException("The order total is now ₹" + totalAmount.toPlainString() + " (you were shown ₹"
                    + request.getExpectedTotal().toPlainString() + "). Prices changed — please review your cart before paying.");
        }

        Long shippingAddressId = request.getShippingAddressId();
        Long billingAddressId = request.getBillingAddressId() != null ? request.getBillingAddressId() : shippingAddressId;
        AddressSnapshotDto shippingDto = userClient.getAddress(shippingAddressId, bearerToken);
        AddressSnapshotDto billingDto = billingAddressId.equals(shippingAddressId)
                ? shippingDto
                : userClient.getAddress(billingAddressId, bearerToken);

        String correlationId = UUID.randomUUID().toString();

        Order order = Order.builder()
                .paymentMethod(paymentMethod)
                .paymentReference(paymentMethod == PaymentMethod.UPI ? paymentReference : null)
                .orderNumber(generateUniqueOrderNumber())
                .userId(userId)
                .status(OrderStatus.PENDING)
                .subtotal(subtotal)
                .gstAmount(gstTotal)
                .shippingCharge(shippingCharge)
                .discountAmount(discountAmount)
                .totalAmount(totalAmount)
                .shippingAddress(toSnapshot(shippingDto))
                .billingAddress(toSnapshot(billingDto))
                .correlationId(correlationId)
                .build();
        items.forEach(order::addItem);
        order = orders.save(order);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyKey record = idempotencyKeys.findByKeyAndUserId(idempotencyKey, userId).orElseGet(IdempotencyKey::new);
            record.setKey(idempotencyKey);
            record.setUserId(userId);
            record.setOrderId(order.getId());
            idempotencyKeys.save(record);
        }

        order.setStatus(OrderStatus.STOCK_RESERVATION_PENDING);

        List<OrderLineItem> lineItemsForEvent = items.stream()
                .map(i -> new OrderLineItem(i.getVariantId(), i.getSku(), i.getProductName(), i.getQuantity(), i.getUnitPrice(), i.getGstPercentage()))
                .toList();

        outbox.enqueue(order.getId(), "ORDER_CREATED", AppConstants.TOPIC_ORDER_CREATED,
                OrderCreatedEvent.of(order.getId(), order.getOrderNumber(), userId, lineItemsForEvent, totalAmount, correlationId),
                correlationId);
        outbox.enqueue(order.getId(), "STOCK_RESERVATION_REQUESTED", AppConstants.TOPIC_STOCK_RESERVATION_REQUESTED,
                StockReservationRequestedEvent.of(order.getId(), lineItemsForEvent, correlationId),
                correlationId);

        clearCartAfterCommit(bearerToken);

        log.info("Order created: id={}, orderNumber={}, userId={}, total={}", order.getId(), order.getOrderNumber(), userId, totalAmount);
        return toResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long userId, Long orderId) {
        return toResponse(order(orderId, userId));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<OrderSummaryResponse> listOrders(Long userId, int page, int size) {
        Page<Order> result = orders.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
        return PagedResponse.<OrderSummaryResponse>builder()
                .content(result.getContent().stream().map(this::toSummary).toList())
                .pageNo(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<OrderSummaryResponse> listAllOrders(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<Order> result;
        if (status == null || status.isBlank()) {
            result = orders.findAllByOrderByCreatedAtDesc(pageable);
        } else {
            OrderStatus parsed;
            try {
                parsed = OrderStatus.valueOf(status.toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Unknown order status: " + status);
            }
            result = orders.findByStatusOrderByCreatedAtDesc(parsed, pageable);
        }
        return PagedResponse.<OrderSummaryResponse>builder()
                .content(result.getContent().stream().map(this::toSummary).toList())
                .pageNo(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getAnyOrder(Long orderId) {
        return toResponse(orders.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId)));
    }

    @Override
    public OrderResponse adminCancelOrder(Long orderId, CancelOrderRequest request) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId));
        return cancel(order, request);
    }

    @Override
    public OrderResponse cancelOrder(Long userId, Long orderId, CancelOrderRequest request) {
        return cancel(order(orderId, userId), request);
    }

    private OrderResponse cancel(Order order, CancelOrderRequest request) {
        Long orderId = order.getId();
        OrderStatus current = order.getStatus();

        if (current == OrderStatus.CANCELLATION_PENDING || current == OrderStatus.CANCELLED) {
            return toResponse(order); // already in progress or done — idempotent on repeated calls
        }
        if (order.isDispatched()) {
            throw new BadRequestException("This order has already been dispatched and can no longer be cancelled. Please contact support for a return.");
        }
        stateMachine.requireValidOrNoop(current, OrderStatus.CANCELLATION_PENDING);

        order.setStatus(OrderStatus.CANCELLATION_PENDING);
        order.setCancelReason(request.getReason());

        // Releasing stock that was never reserved is a safe no-op on Inventory's
        // side (see InventoryServiceImpl.releaseReservation), so this is sent
        // unconditionally rather than branching on how far the order had gotten.
        outbox.enqueue(order.getId(), "STOCK_RELEASE_REQUESTED", AppConstants.TOPIC_STOCK_RELEASE_REQUESTED,
                StockReleaseRequestedEvent.of(order.getId(), "Order cancelled: " + nullToEmpty(request.getReason()), order.getCorrelationId()),
                order.getCorrelationId());

        // Money has only been captured once the order is CONFIRMED (or while a
        // payment is in flight at PAYMENT_PROCESSING). Payment Service treats a
        // refund request for a payment that never succeeded as a no-op, so
        // sending it for PAYMENT_PROCESSING is safe either way.
        if (current == OrderStatus.CONFIRMED || current == OrderStatus.PAYMENT_PROCESSING) {
            outbox.enqueue(order.getId(), "REFUND_REQUESTED", AppConstants.TOPIC_REFUND_REQUESTED,
                    RefundRequestedEvent.of(order.getId(), null, order.getTotalAmount(),
                            "Order cancelled: " + nullToEmpty(request.getReason()), order.getCorrelationId()),
                    order.getCorrelationId());
        }

        log.info("Order cancellation requested: id={}, previousStatus={}", orderId, current);
        return toResponse(order);
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private Order order(Long orderId, Long userId) {
        return orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId));
    }

    private String generateUniqueOrderNumber() {
        String datePart = LocalDate.now().format(ORDER_DATE_FORMAT);
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "ORD-" + datePart + "-" + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
            if (orders.findByOrderNumber(candidate).isEmpty()) {
                return candidate;
            }
        }
        // Astronomically unlikely to be reached; UUID suffix guarantees uniqueness as a last resort.
        return "ORD-" + datePart + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private void clearCartAfterCommit(String bearerToken) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cartClient.clearCart(bearerToken);
                }
            });
        } else {
            cartClient.clearCart(bearerToken);
        }
    }

    private AddressSnapshot toSnapshot(AddressSnapshotDto dto) {
        return AddressSnapshot.builder()
                .recipientName(dto.recipientName())
                .phone(dto.phone())
                .line1(dto.line1())
                .line2(dto.line2())
                .city(dto.city())
                .state(dto.state())
                .pincode(dto.pincode())
                .country(dto.country())
                .build();
    }

    private AddressResponse toAddressResponse(AddressSnapshot a) {
        if (a == null) return null;
        return AddressResponse.builder()
                .recipientName(a.getRecipientName())
                .phone(a.getPhone())
                .line1(a.getLine1())
                .line2(a.getLine2())
                .city(a.getCity())
                .state(a.getState())
                .pincode(a.getPincode())
                .country(a.getCountry())
                .build();
    }

    private OrderResponse toResponse(Order order) {
        return OrderResponse.builder()
                .id(order.getId())
                .orderNumber(order.getOrderNumber())
                .status(order.getStatus().name())
                .items(order.getItems().stream().map(this::toItemResponse).toList())
                .subtotal(order.getSubtotal())
                .gstAmount(order.getGstAmount())
                .shippingCharge(order.getShippingCharge())
                .discountAmount(order.getDiscountAmount())
                .totalAmount(order.getTotalAmount())
                .shippingAddress(toAddressResponse(order.getShippingAddress()))
                .billingAddress(toAddressResponse(order.getBillingAddress()))
                .cancelReason(order.getCancelReason())
                .paymentMethod(order.getPaymentMethod() == null ? null : order.getPaymentMethod().name())
                .paymentReference(order.getPaymentReference())
                .failureReason(order.getFailureReason())
                .dispatched(order.isDispatched())
                .trackingNumber(order.getTrackingNumber())
                .createdAt(order.getCreatedAt())
                .build();
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        return OrderItemResponse.builder()
                .variantId(item.getVariantId())
                .sku(item.getSku())
                .productName(item.getProductName())
                .brandName(item.getBrandName())
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                .gstPercentage(item.getGstPercentage())
                .lineSubtotal(item.getLineSubtotal())
                .lineGstAmount(item.getLineGstAmount())
                .lineTotal(item.getLineTotal())
                .build();
    }

    private OrderSummaryResponse toSummary(Order order) {
        return OrderSummaryResponse.builder()
                .id(order.getId())
                .orderNumber(order.getOrderNumber())
                .status(order.getStatus().name())
                .itemCount(order.getItems().size())
                .totalAmount(order.getTotalAmount())
                .createdAt(order.getCreatedAt())
                .build();
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
