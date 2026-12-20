package com.devanshelectricals.product.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class ProductRequest {

    @NotBlank
    @Size(max = 160)
    private String name;

    private String description;

    @NotNull
    private Long categoryId;

    private List<String> imageUrls;
}
