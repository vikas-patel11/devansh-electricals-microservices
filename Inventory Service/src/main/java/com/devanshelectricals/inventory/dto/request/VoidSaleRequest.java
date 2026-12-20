package com.devanshelectricals.inventory.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VoidSaleRequest(@NotBlank(message = "Give a reason") @Size(max = 255) String reason) {
}
