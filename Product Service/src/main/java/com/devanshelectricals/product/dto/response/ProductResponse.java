package com.devanshelectricals.product.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class ProductResponse {

    private Long id;
    private String name;
    private String description;
    private Long categoryId;
    private String categoryName;
    private List<String> imageUrls;
    private boolean active;
    private List<ProductVariantResponse> variants;
    private LocalDateTime createdAt;
}
