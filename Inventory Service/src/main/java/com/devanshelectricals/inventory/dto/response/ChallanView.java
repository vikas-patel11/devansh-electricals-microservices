package com.devanshelectricals.inventory.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ChallanView(
        Long id,
        String challanNumber,
        LocalDate challanDate,
        String direction,
        String purpose,
        String status,
        String partyType,
        Long partyId,
        String partyName,
        String partyAddress,
        String partyPhone,
        String partyGstin,
        String partyStateCode,
        String referenceNumber,
        String vehicleNumber,
        String transporterName,
        String ewayBillNumber,
        boolean returnable,
        LocalDate expectedReturnDate,
        boolean affectsStock,
        boolean showRates,
        boolean withGst,
        BigDecimal totalQuantity,
        BigDecimal taxableAmount,
        BigDecimal gstAmount,
        BigDecimal totalAmount,
        String notes,
        String cancelReason,
        Long offlineSaleId,
        String billNumber,
        LocalDateTime createdAt,
        /** Detail endpoint only. */
        List<Line> lines
) {
    public record Line(
            Long id,
            Long variantId,
            String sku,
            String description,
            String hsnCode,
            String unit,
            BigDecimal quantity,
            BigDecimal rate,
            BigDecimal amount,
            BigDecimal gstPercentage,
            BigDecimal gstAmount,
            BigDecimal returnedQuantity
    ) {
    }
}
