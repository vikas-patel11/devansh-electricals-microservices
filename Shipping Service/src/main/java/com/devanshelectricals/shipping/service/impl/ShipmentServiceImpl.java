package com.devanshelectricals.shipping.service.impl;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.kafka.event.*;
import com.devanshelectricals.shipping.courier.CourierProvider;
import com.devanshelectricals.shipping.dto.DispatchRequest;
import com.devanshelectricals.shipping.dto.ShipmentResponse;
import com.devanshelectricals.shipping.dto.StatusUpdateRequest;
import com.devanshelectricals.shipping.entity.Shipment;
import com.devanshelectricals.shipping.entity.TrackingEvent;
import com.devanshelectricals.shipping.enums.ShipmentStatus;
import com.devanshelectricals.shipping.event.ShippingEventPublisher;
import com.devanshelectricals.shipping.repository.ShipmentRepository;
import com.devanshelectricals.shipping.repository.TrackingEventRepository;
import com.devanshelectricals.shipping.service.ShipmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ShipmentServiceImpl implements ShipmentService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ShipmentRepository shipments;
    private final TrackingEventRepository tracking;
    private final CourierProvider courier;
    private final ShippingEventPublisher publisher;

    @Override
    public void createForConfirmedOrder(OrderConfirmedEvent event) {
        if (shipments.existsByOrderId(event.orderId())) {
            log.info("Shipment already exists for orderId={}, skipping", event.orderId());
            return;
        }
        ShippingAddress a = event.shippingAddress();
        if (a == null) {
            log.error("OrderConfirmedEvent for orderId={} has no shipping address — cannot create shipment", event.orderId());
            return;
        }
        Shipment shipment = shipments.save(Shipment.builder()
                .shipmentNumber(generateShipmentNumber())
                .orderId(event.orderId())
                .orderNumber(event.orderNumber())
                .userId(event.userId())
                .status(ShipmentStatus.CREATED)
                .itemCount(event.itemCount())
                .orderValue(event.totalAmount())
                .recipientName(a.recipientName())
                .phone(a.phone())
                .line1(a.line1())
                .line2(a.line2())
                .city(a.city())
                .state(a.state())
                .pincode(a.pincode())
                .country(a.country())
                .correlationId(event.correlationId() != null ? event.correlationId() : "n/a")
                .build());
        track(shipment, ShipmentStatus.CREATED, null, "Shipment created, awaiting dispatch");

        publisher.publishAfterCommit(AppConstants.TOPIC_SHIPMENT_CREATED, shipment.getOrderId(),
                ShipmentCreatedEvent.of(shipment.getOrderId(), shipment.getId(), shipment.getShipmentNumber(), shipment.getCorrelationId()));
        log.info("Shipment {} created for orderId={}", shipment.getShipmentNumber(), event.orderId());
    }

    @Override
    public void cancelForOrder(Long orderId, String reason) {
        shipments.findByOrderId(orderId).ifPresent(shipment -> {
            if (shipment.getStatus() == ShipmentStatus.CANCELLED) {
                return;
            }
            if (!shipment.getStatus().canMoveTo(ShipmentStatus.CANCELLED)) {
                // Order Service blocks self-cancellation after dispatch, so this
                // only happens on an admin path or a race — surface it, don't hide it.
                log.error("Order {} cancelled but shipment {} is already {} — needs manual return handling",
                        orderId, shipment.getShipmentNumber(), shipment.getStatus());
                return;
            }
            shipment.setStatus(ShipmentStatus.CANCELLED);
            track(shipment, ShipmentStatus.CANCELLED, null, "Order cancelled" + (reason != null ? ": " + reason : ""));
            log.info("Shipment {} cancelled", shipment.getShipmentNumber());
        });
    }

    @Override
    @Transactional(readOnly = true)
    public ShipmentResponse getForOrder(Long orderId, Long requestingUserId, boolean isAdmin) {
        Shipment shipment = shipments.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment", "orderId", orderId));
        if (!isAdmin && !shipment.getUserId().equals(requestingUserId)) {
            throw new ResourceNotFoundException("Shipment", "orderId", orderId);
        }
        return toResponse(shipment);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<ShipmentResponse> list(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<Shipment> result;
        if (status != null && !status.isBlank()) {
            ShipmentStatus parsed;
            try {
                parsed = ShipmentStatus.valueOf(status.toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Unknown shipment status: " + status);
            }
            result = shipments.findByStatusOrderByCreatedAtAsc(parsed, pageable);
        } else {
            result = shipments.findAllByOrderByCreatedAtDesc(pageable);
        }
        return PagedResponse.<ShipmentResponse>builder()
                .content(result.getContent().stream().map(this::toResponse).toList())
                .pageNo(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Override
    public ShipmentResponse dispatch(Long shipmentId, DispatchRequest request) {
        Shipment shipment = shipment(shipmentId);
        requireTransition(shipment, ShipmentStatus.DISPATCHED);

        String trackingNumber = courier.book(shipment, request.getTrackingNumber());
        shipment.setTrackingNumber(trackingNumber);
        shipment.setCourierName(request.getCourierName() != null && !request.getCourierName().isBlank()
                ? request.getCourierName() : courier.name());
        shipment.setStatus(ShipmentStatus.DISPATCHED);
        shipment.setDispatchedAt(LocalDateTime.now());
        track(shipment, ShipmentStatus.DISPATCHED, request.getLocation(),
                "Handed to " + shipment.getCourierName() + ", tracking " + trackingNumber);

        publisher.publishAfterCommit(AppConstants.TOPIC_SHIPMENT_DISPATCHED, shipment.getOrderId(),
                ShipmentDispatchedEvent.of(shipment.getOrderId(), shipment.getId(), trackingNumber, shipment.getCorrelationId()));
        notifyCustomer(shipment, "SHIPMENT_DISPATCHED", Map.of(
                "orderNumber", shipment.getOrderNumber(),
                "courierName", shipment.getCourierName(),
                "trackingNumber", trackingNumber));

        log.info("Shipment {} dispatched via {}, tracking={}", shipment.getShipmentNumber(), shipment.getCourierName(), trackingNumber);
        return toResponse(shipment);
    }

    @Override
    public ShipmentResponse updateStatus(Long shipmentId, StatusUpdateRequest request) {
        Shipment shipment = shipment(shipmentId);
        ShipmentStatus next = request.getStatus();
        if (next == ShipmentStatus.DISPATCHED || next == ShipmentStatus.CREATED || next == ShipmentStatus.CANCELLED) {
            throw new BadRequestException("Use the dispatch endpoint for DISPATCHED; CREATED and CANCELLED are set automatically.");
        }
        requireTransition(shipment, next);
        shipment.setStatus(next);
        track(shipment, next, request.getLocation(), request.getNote());

        if (next == ShipmentStatus.DELIVERED) {
            shipment.setDeliveredAt(LocalDateTime.now());
            publisher.publishAfterCommit(AppConstants.TOPIC_SHIPMENT_DELIVERED, shipment.getOrderId(),
                    ShipmentDeliveredEvent.of(shipment.getOrderId(), shipment.getId(), shipment.getCorrelationId()));
            notifyCustomer(shipment, "SHIPMENT_DELIVERED", Map.of("orderNumber", shipment.getOrderNumber()));
        } else if (next == ShipmentStatus.DELIVERY_FAILED) {
            notifyCustomer(shipment, "SHIPMENT_DELIVERY_FAILED", Map.of(
                    "orderNumber", shipment.getOrderNumber(),
                    "reason", request.getNote() != null ? request.getNote() : "Delivery attempt unsuccessful"));
        }

        log.info("Shipment {} → {}", shipment.getShipmentNumber(), next);
        return toResponse(shipment);
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private void requireTransition(Shipment shipment, ShipmentStatus next) {
        if (!shipment.getStatus().canMoveTo(next)) {
            throw new ConflictException("Cannot move shipment from " + shipment.getStatus() + " to " + next);
        }
    }

    private void track(Shipment shipment, ShipmentStatus status, String location, String note) {
        tracking.save(TrackingEvent.builder()
                .shipmentId(shipment.getId())
                .status(status)
                .location(location)
                .note(note)
                .build());
    }

    private void notifyCustomer(Shipment shipment, String templateKey, Map<String, String> params) {
        publisher.publishAfterCommit(AppConstants.TOPIC_NOTIFICATION_REQUESTED, shipment.getOrderId(),
                NotificationRequestedEvent.of(shipment.getUserId(), null, "EMAIL", templateKey, params, shipment.getCorrelationId()));
    }

    private String generateShipmentNumber() {
        String date = LocalDate.now().format(DATE);
        String candidate;
        do {
            candidate = "SHP-" + date + "-" + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
        } while (shipments.existsByShipmentNumber(candidate));
        return candidate;
    }

    private Shipment shipment(Long id) {
        return shipments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Shipment", "id", id));
    }

    private ShipmentResponse toResponse(Shipment s) {
        return ShipmentResponse.builder()
                .id(s.getId())
                .shipmentNumber(s.getShipmentNumber())
                .orderId(s.getOrderId())
                .orderNumber(s.getOrderNumber())
                .status(s.getStatus().name())
                .courierName(s.getCourierName())
                .trackingNumber(s.getTrackingNumber())
                .itemCount(s.getItemCount())
                .orderValue(s.getOrderValue())
                .recipientName(s.getRecipientName())
                .phone(s.getPhone())
                .line1(s.getLine1())
                .line2(s.getLine2())
                .city(s.getCity())
                .state(s.getState())
                .pincode(s.getPincode())
                .country(s.getCountry())
                .dispatchedAt(s.getDispatchedAt())
                .deliveredAt(s.getDeliveredAt())
                .createdAt(s.getCreatedAt())
                .tracking(tracking.findByShipmentIdOrderByCreatedAtAsc(s.getId()).stream()
                        .map(t -> ShipmentResponse.Tracking.builder()
                                .status(t.getStatus().name()).location(t.getLocation()).note(t.getNote()).at(t.getCreatedAt())
                                .build())
                        .toList())
                .build();
    }
}
