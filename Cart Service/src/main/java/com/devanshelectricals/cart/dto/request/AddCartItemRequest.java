package com.devanshelectricals.cart.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AddCartItemRequest {

    @NotNull
    private Long variantId;

    @NotNull
    @Min(1)
    @Max(999)
    private Integer quantity;
}
