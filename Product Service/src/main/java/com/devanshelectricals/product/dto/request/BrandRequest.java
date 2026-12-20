package com.devanshelectricals.product.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class BrandRequest {

    @NotBlank
    private String name;

    private String logoUrl;

    private String description;
}
