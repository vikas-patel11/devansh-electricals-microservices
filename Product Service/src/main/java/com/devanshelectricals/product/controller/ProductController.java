package com.devanshelectricals.product.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.product.dto.request.BrandRequest;
import com.devanshelectricals.product.dto.request.CategoryRequest;
import com.devanshelectricals.product.dto.request.ProductRequest;
import com.devanshelectricals.product.dto.request.ProductVariantRequest;
import com.devanshelectricals.product.dto.response.*;
import com.devanshelectricals.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Product Catalog", description = "Public catalog browsing, comparison, and administrator product-management endpoints")
public class ProductController {
    private final ProductService service;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Search active products", description = "Search by name and optionally filter by category or brand.")
    public ApiResponse<PagedResponse<ProductSummaryResponse>> search(@RequestParam(required = false) String query, @RequestParam(required = false) Long categoryId, @RequestParam(required = false) Long brandId, @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "12") @Min(1) @Max(100) int size, @RequestParam(defaultValue = "newest") String sort) {
        log.debug("Catalog search: queryPresent={}, categoryId={}, brandId={}, page={}, size={}, sort={}", query != null && !query.isBlank(), categoryId, brandId, page, size, sort);
        return ApiResponse.success("Products fetched", service.search(query, categoryId, brandId, page, size, sort));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get product detail")
    public ApiResponse<ProductResponse> get(@PathVariable Long id) {
        log.debug("Fetching product: productId={}", id);
        return ApiResponse.success("Product fetched", service.getProduct(id));
    }

    @GetMapping(value = "/{id}/related", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Related products", description = "Other active products in the same category.")
    public ApiResponse<List<ProductSummaryResponse>> related(@PathVariable Long id,
                                                             @RequestParam(defaultValue = "8") @Min(1) @Max(24) int limit) {
        return ApiResponse.success("Related products fetched", service.getRelated(id, limit));
    }

    @GetMapping(value = "/variants/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get a single variant", description = "Used by other services (Cart, Order, Inventory) to resolve a variant's current price and status over REST.")
    public ApiResponse<ProductVariantResponse> getVariant(@PathVariable Long id) {
        log.debug("Fetching variant: variantId={}", id);
        return ApiResponse.success("Variant fetched", service.getVariant(id));
    }

    @GetMapping(value = "/compare", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Compare product variants", description = "Compares between two and four variants of the same product.")
    public ApiResponse<CompareResponse> compare(@RequestParam List<Long> variantIds) {
        log.debug("Comparing product variants: variantCount={}", variantIds.size());
        return ApiResponse.success("Comparison fetched", service.compare(variantIds));
    }

    @GetMapping(value = "/categories", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List active categories")
    public ApiResponse<List<CategoryResponse>> categories() {
        log.debug("Fetching active categories");
        return ApiResponse.success("Categories fetched", service.getCategories());
    }

    @GetMapping(value = "/category-brands", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Product count and brands for every category")
    public ApiResponse<List<CategoryBrandsResponse>> categoryBrands() {
        return ApiResponse.success("Category brands fetched", service.getCategoryBrands());
    }

    @GetMapping(value = "/brands", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List active brands")
    public ApiResponse<List<BrandResponse>> brands() {
        log.debug("Fetching active brands");
        return ApiResponse.success("Brands fetched", service.getBrands());
    }

    @PostMapping(value = "/admin/categories", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create category", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<CategoryResponse> createCategory(@Valid @RequestBody CategoryRequest r) {
        log.info("Creating category: name={}", r.getName());
        return ApiResponse.success("Category created", service.createCategory(r));
    }

    @PutMapping(value = "/admin/categories/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update category", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<CategoryResponse> updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest r) {
        log.info("Updating category: categoryId={}", id);
        return ApiResponse.success("Category updated", service.updateCategory(id, r));
    }

    @DeleteMapping("/admin/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate category", security = @SecurityRequirement(name = "Bearer"))
    public void deleteCategory(@PathVariable Long id) {
        log.info("Deactivating category: categoryId={}", id);
        service.deactivateCategory(id);
    }

    @PostMapping(value = "/admin/brands", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create brand", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<BrandResponse> createBrand(@Valid @RequestBody BrandRequest r) {
        log.info("Creating brand: name={}", r.getName());
        return ApiResponse.success("Brand created", service.createBrand(r));
    }

    @PutMapping(value = "/admin/brands/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update brand", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<BrandResponse> updateBrand(@PathVariable Long id, @Valid @RequestBody BrandRequest r) {
        log.info("Updating brand: brandId={}", id);
        return ApiResponse.success("Brand updated", service.updateBrand(id, r));
    }

    @DeleteMapping("/admin/brands/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate brand", security = @SecurityRequirement(name = "Bearer"))
    public void deleteBrand(@PathVariable Long id) {
        log.info("Deactivating brand: brandId={}", id);
        service.deactivateBrand(id);
    }

    @PostMapping(value = "/admin", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create product", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ProductResponse> create(@Valid @RequestBody ProductRequest r) {
        log.info("Creating product: name={}, categoryId={}", r.getName(), r.getCategoryId());
        return ApiResponse.success("Product created", service.createProduct(r));
    }

    @PutMapping(value = "/admin/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update product", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ProductResponse> update(@PathVariable Long id, @Valid @RequestBody ProductRequest r) {
        log.info("Updating product: productId={}, categoryId={}", id, r.getCategoryId());
        return ApiResponse.success("Product updated", service.updateProduct(id, r));
    }

    @DeleteMapping("/admin/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate product", security = @SecurityRequirement(name = "Bearer"))
    public void delete(@PathVariable Long id) {
        log.info("Deactivating product: productId={}", id);
        service.deactivateProduct(id);
    }

    @PostMapping(value = "/admin/variants", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create product variant", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ProductVariantResponse> createVariant(@Valid @RequestBody ProductVariantRequest r) {
        log.info("Creating product variant: productId={}, brandId={}, sku={}", r.getProductId(), r.getBrandId(), r.getSku());
        return ApiResponse.success("Variant created", service.createVariant(r));
    }

    @PutMapping(value = "/admin/variants/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update product variant", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ProductVariantResponse> updateVariant(@PathVariable Long id, @Valid @RequestBody ProductVariantRequest r) {
        log.info("Updating product variant: variantId={}, productId={}, brandId={}", id, r.getProductId(), r.getBrandId());
        return ApiResponse.success("Variant updated", service.updateVariant(id, r));
    }

    @PostMapping(value = "/admin/variants/resync-inventory", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Re-send every variant to Inventory Service",
            description = "Creates any missing inventory records (e.g. variants created while Kafka was down). Safe to run any number of times.",
            security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<Integer> resyncInventory() {
        log.info("Admin requested inventory resync");
        return ApiResponse.success("Variants sent to Inventory Service", service.resyncInventory());
    }

    @DeleteMapping("/admin/variants/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate product variant", security = @SecurityRequirement(name = "Bearer"))
    public void deleteVariant(@PathVariable Long id) {
        log.info("Deactivating product variant: variantId={}", id);
        service.deactivateVariant(id);
    }
}
