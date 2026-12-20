package com.devanshelectricals.product.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CompareResponse {

    private List<ProductVariantResponse> variants;
    private String productName;
    private String categoryName;
}
