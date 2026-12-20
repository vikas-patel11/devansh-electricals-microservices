package com.devanshelectricals.product.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductVariantRequest {

    @NotNull
    private Long productId;

    @NotNull
    private Long brandId;

    @NotBlank
    @Size(max = 80)
    private String sku;

    @NotNull
    @DecimalMin("0.01")
    private BigDecimal price;

    /** Optional; must be <= price (validated in the service layer). Null clears any active discount. */
    @DecimalMin("0.00")
    private BigDecimal discountPrice;

    @DecimalMin("0.00")
    private BigDecimal gstPercentage;

    private String specifications;

    @NotBlank
    private String unit;

    private String size;

    private String color;

    @DecimalMin("0.000")
    private BigDecimal weight;
}
