package com.devanshelectricals.product.service;

import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.product.dto.request.BrandRequest;
import com.devanshelectricals.product.dto.request.CategoryRequest;
import com.devanshelectricals.product.dto.request.ProductRequest;
import com.devanshelectricals.product.dto.request.ProductVariantRequest;
import com.devanshelectricals.product.dto.response.*;

import java.util.List;

public interface ProductService {

    // ---------------------------------------------------------------- catalog
    PagedResponse<ProductSummaryResponse> search(String query, Long categoryId, Long brandId,
                                                  int page, int size, String sort);

    ProductResponse getProduct(Long id);

    /** Other active products in the same category, newest first, excluding the product itself. */
    List<ProductSummaryResponse> getRelated(Long productId, int limit);

    List<CategoryResponse> getCategories();

    List<BrandResponse> getBrands();

    /** Product count and brands per category (most products first). */
    List<CategoryBrandsResponse> getCategoryBrands();

    CompareResponse compare(List<Long> ids);

    // ------------------------------------------------------------- categories
    CategoryResponse createCategory(CategoryRequest r);

    CategoryResponse updateCategory(Long id, CategoryRequest r);

    void deactivateCategory(Long id);

    // ----------------------------------------------------------------- brands
    BrandResponse createBrand(BrandRequest r);

    BrandResponse updateBrand(Long id, BrandRequest r);

    void deactivateBrand(Long id);

    // --------------------------------------------------------------- products
    ProductResponse createProduct(ProductRequest r);

    ProductResponse updateProduct(Long id, ProductRequest r);

    void deactivateProduct(Long id);

    // --------------------------------------------------------------- variants
    ProductVariantResponse createVariant(ProductVariantRequest r);

    ProductVariantResponse updateVariant(Long id, ProductVariantRequest r);

    void deactivateVariant(Long id);

    /**
     * Re-publishes a catalog event for every variant so Inventory Service can
     * create any inventory rows it missed (e.g. variants created while Kafka was
     * down). Safe to repeat: Inventory's handling is idempotent.
     *
     * @return number of variants re-published
     */
    int resyncInventory();

    /** Used by Inventory Service's REST client (and anything else) to resolve a variant by id without the detail-page shaping. */
    ProductVariantResponse getVariant(Long id);
}
