package com.devanshelectricals.product.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class BrandResponse {

    private Long id;
    private String name;
    private String logoUrl;
    private String description;
    private boolean active;
    private LocalDateTime createdAt;
}
