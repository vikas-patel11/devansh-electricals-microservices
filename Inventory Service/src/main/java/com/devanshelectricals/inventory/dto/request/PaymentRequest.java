package com.devanshelectricals.inventory.dto.request;

import com.devanshelectricals.inventory.enums.PaymentMode;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Money received from a customer, or paid to a supplier. */
public record PaymentRequest(
        @NotNull @DecimalMin(value = "0.01", message = "Enter an amount") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull(message = "Choose how it was paid") PaymentMode mode,
        @PastOrPresent LocalDate date,
        @Size(max = 255) String note
) {
}
