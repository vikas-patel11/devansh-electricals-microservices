package com.devanshelectricals.inventory.dto.request;

import com.devanshelectricals.inventory.enums.ChallanEnums;
import com.devanshelectricals.inventory.enums.PartyType;
import com.devanshelectricals.inventory.enums.PaymentMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Request bodies for delivery challans. */
public final class ChallanRequests {

    private ChallanRequests() {
    }

    public record Create(
            @NotNull(message = "Choose outward (sending) or inward (receiving)") ChallanEnums.Direction direction,
            @NotNull(message = "Choose the purpose") ChallanEnums.Purpose purpose,
            /** Defaults to today. */
            @PastOrPresent LocalDate challanDate,
            /** Link to a customer/supplier account (optional); its details fill the blanks below. */
            PartyType partyType,
            Long partyId,
            @Size(max = 160) String partyName,
            @Size(max = 300) String partyAddress,
            @Pattern(regexp = "^$|^[0-9+\\- ]{6,20}$", message = "Enter a valid phone number") String partyPhone,
            @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "Enter a valid 15-character GSTIN") String partyGstin,
            @Pattern(regexp = "^$|^[0-9]{2}$", message = "State code is two digits") String partyStateCode,
            @Size(max = 60) String referenceNumber,
            @Size(max = 20) String vehicleNumber,
            @Size(max = 120) String transporterName,
            @Pattern(regexp = "^$|^[0-9]{12}$", message = "E-way bill number is 12 digits") String ewayBillNumber,
            boolean returnable,
            LocalDate expectedReturnDate,
            boolean affectsStock,
            boolean showRates,
            boolean withGst,
            @Size(max = 500) String notes,
            @NotEmpty(message = "Add at least one item") @Size(max = 300) List<@Valid Line> items
    ) {
    }

    public record Line(
            /** A stocked model; leave empty for a free-text item. */
            Long variantId,
            /** Required for free-text items; defaults to the product name for stocked ones. */
            @Size(max = 300) String description,
            @Pattern(regexp = "^$|^[0-9]{4,8}$", message = "HSN code is 4 to 8 digits") String hsnCode,
            @Size(max = 20) String unit,
            @NotNull @DecimalMin(value = "0.001", message = "Quantity must be more than 0") @Digits(integer = 10, fraction = 3) BigDecimal quantity,
            /** Per unit, before GST. Defaults to 0 (e.g. repair/sample with no value shown). */
            @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal rate,
            @DecimalMin("0.00") @DecimalMax("50.00") BigDecimal gstPercentage
    ) {
    }

    /** Goods coming back on a returnable outward challan. */
    public record Return(
            @NotEmpty(message = "Enter what came back") List<@Valid ReturnLine> items,
            @Size(max = 255) String note
    ) {
    }

    public record ReturnLine(@NotNull Long lineId, @NotNull @DecimalMin("0.001") @Digits(integer = 10, fraction = 3) BigDecimal quantity) {
    }

    public record Cancel(@NotBlank(message = "Give a reason") @Size(max = 255) String reason) {
    }

    /** Turn an outward challan's remaining goods into a counter bill. */
    public record ConvertToBill(
            @NotNull(message = "Choose how the customer paid") PaymentMode paymentMode,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal amountPaid,
            /** Defaults to the challan's GST setting. */
            Boolean withGst
    ) {
    }
}
