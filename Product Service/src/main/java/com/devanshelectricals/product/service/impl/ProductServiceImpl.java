package com.devanshelectricals.product.service.impl;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.product.dto.request.BrandRequest;
import com.devanshelectricals.product.dto.request.CategoryRequest;
import com.devanshelectricals.product.dto.request.ProductRequest;
import com.devanshelectricals.product.dto.request.ProductVariantRequest;
import com.devanshelectricals.product.dto.response.*;
import com.devanshelectricals.product.entity.Brand;
import com.devanshelectricals.product.entity.Category;
import com.devanshelectricals.product.entity.Product;
import com.devanshelectricals.product.entity.ProductVariant;
import com.devanshelectricals.product.enums.ProductStatus;
import com.devanshelectricals.product.event.ProductEventPublisher;
import com.devanshelectricals.product.repository.BrandRepository;
import com.devanshelectricals.product.repository.CategoryRepository;
import com.devanshelectricals.product.repository.ProductRepository;
import com.devanshelectricals.product.repository.ProductVariantRepository;
import com.devanshelectricals.product.service.ProductService;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductServiceImpl implements ProductService {

    private static final String CACHE_PRODUCT_DETAIL = "product-detail";
    private static final String CACHE_CATEGORIES = "categories";
    private static final String CACHE_BRANDS = "brands";

    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final ProductEventPublisher events;

    // ---------------------------------------------------------------- catalog

    public PagedResponse<ProductSummaryResponse> search(String query, Long categoryId, Long brandId,
                                                        int page, int size, String sort) {
        Sort sorting = "name".equals(sort) ? Sort.by("name").ascending() : Sort.by("createdAt").descending();
        Specification<Product> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("active")));
            if (query != null && !query.isBlank())
                predicates.add(cb.like(cb.lower(root.get("name")), "%" + query.trim().toLowerCase() + "%"));
            if (categoryId != null)
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            if (brandId != null) {
                // EXISTS subquery — filters in the database instead of loading
                // every variant of the brand into memory first.
                Subquery<Long> sub = cq.subquery(Long.class);
                var variant = sub.from(ProductVariant.class);
                sub.select(variant.get("id")).where(
                        cb.equal(variant.get("product").get("id"), root.get("id")),
                        cb.equal(variant.get("brand").get("id"), brandId),
                        cb.equal(variant.get("status"), ProductStatus.ACTIVE));
                predicates.add(cb.exists(sub));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Product> result = products.findAll(spec, PageRequest.of(page, size, sorting));

        // Batch-load active variants for the whole page in ONE query (avoids N+1).
        List<Long> pageProductIds = result.getContent().stream().map(Product::getId).toList();
        Map<Long, List<ProductVariant>> variantsByProduct = pageProductIds.isEmpty() ? Map.of()
                : variants.findByProductIdInAndStatus(pageProductIds, ProductStatus.ACTIVE).stream()
                        .collect(Collectors.groupingBy(v -> v.getProduct().getId()));

        List<ProductSummaryResponse> content = result.getContent().stream()
                .map(p -> summary(p, variantsByProduct.getOrDefault(p.getId(), List.of())))
                .toList();
        return PagedResponse.<ProductSummaryResponse>builder()
                .content(content)
                .pageNo(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Override
    public List<ProductSummaryResponse> getRelated(Long productId, int limit) {
        Product p = products.findById(productId).filter(Product::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        if (p.getCategory() == null) {
            return List.of();
        }
        // Reuses search(): one page query + one batched variant query, no N+1.
        return search(null, p.getCategory().getId(), null, 0, limit + 1, "newest").getContent().stream()
                .filter(s -> !s.getId().equals(productId))
                .limit(limit)
                .toList();
    }

    @Override
    public ProductVariantResponse getVariant(Long id) {
        ProductVariant v = variants.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Variant not found: " + id));
        return variantResponse(v);
    }

    @Override
    @Cacheable(cacheNames = CACHE_PRODUCT_DETAIL, key = "#id")
    public ProductResponse getProduct(Long id) {
        // Public catalog detail: deactivated products behave as not found,
        // consistent with search() which only returns active products.
        Product p = products.findById(id).filter(Product::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        return productResponse(p);
    }

    @Cacheable(cacheNames = CACHE_CATEGORIES, key = "'active'")
    public List<CategoryResponse> getCategories() {
        return categories.findByActiveTrue().stream().map(this::categoryResponse).toList();
    }

    @Cacheable(cacheNames = CACHE_BRANDS, key = "'active'")
    public List<BrandResponse> getBrands() {
        return brands.findByActiveTrue().stream().map(this::brandResponse).toList();
    }

    @Override
    public List<CategoryBrandsResponse> getCategoryBrands() {
        Map<Long, Long> productCounts = new java.util.HashMap<>();
        for (Object[] r : products.activeCountsByCategory()) {
            productCounts.put((Long) r[0], ((Number) r[1]).longValue());
        }
        Map<Long, List<CategoryBrandsResponse.BrandCount>> brandsByCategory = new java.util.HashMap<>();
        for (Object[] r : variants.categoryBrandCounts(ProductStatus.ACTIVE)) {
            brandsByCategory.computeIfAbsent((Long) r[0], k -> new ArrayList<>())
                    .add(new CategoryBrandsResponse.BrandCount((Long) r[1], (String) r[2], (String) r[3], ((Number) r[4]).longValue()));
        }
        return productCounts.entrySet().stream()
                .map(e -> new CategoryBrandsResponse(e.getKey(), e.getValue(),
                        brandsByCategory.getOrDefault(e.getKey(), List.of()).stream()
                                .sorted(java.util.Comparator.comparingLong(CategoryBrandsResponse.BrandCount::productCount).reversed()
                                        .thenComparing(CategoryBrandsResponse.BrandCount::name))
                                .toList()))
                .toList();
    }

    public CompareResponse compare(List<Long> ids) {
        if (ids == null || new HashSet<>(ids).size() < 2 || ids.size() > 4)
            throw new BadRequestException("Compare between 2 and 4 distinct variants");
        List<ProductVariant> found = variants.findAllById(ids);
        if (found.size() != new HashSet<>(ids).size())
            throw new ResourceNotFoundException("One or more variants were not found");
        Long productId = found.getFirst().getProduct().getId();
        if (found.stream().anyMatch(v -> !v.getProduct().getId().equals(productId)))
            throw new BadRequestException("Only variants of the same product can be compared");
        Product p = found.getFirst().getProduct();
        return CompareResponse.builder()
                .productName(p.getName())
                .categoryName(p.getCategory().getName())
                .variants(found.stream().map(this::variantResponse).toList())
                .build();
    }

    // ------------------------------------------------------------- categories

    @Transactional
    @CacheEvict(cacheNames = CACHE_CATEGORIES, key = "'active'")
    public CategoryResponse createCategory(CategoryRequest r) {
        categories.findByNameIgnoreCase(r.getName()).ifPresent(x -> {
            throw new ConflictException("Category already exists");
        });
        Category saved = categories.save(Category.builder()
                .name(r.getName().trim())
                .description(r.getDescription())
                .imageUrl(r.getImageUrl())
                .build());
        log.info("Category created: id={}, name={}", saved.getId(), saved.getName());
        return categoryResponse(saved);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CACHE_CATEGORIES, key = "'active'"),
            @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, allEntries = true) // category name is embedded in cached product details
    })
    public CategoryResponse updateCategory(Long id, CategoryRequest r) {
        Category c = category(id);
        categories.findByNameIgnoreCase(r.getName()).filter(x -> !x.getId().equals(id)).ifPresent(x -> {
            throw new ConflictException("Category already exists");
        });
        c.setName(r.getName().trim());
        c.setDescription(r.getDescription());
        c.setImageUrl(r.getImageUrl());
        log.info("Category updated: id={}", id);
        return categoryResponse(c);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CACHE_CATEGORIES, key = "'active'"),
            @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, allEntries = true)
    })
    public void deactivateCategory(Long id) {
        category(id).setActive(false);
        log.info("Category deactivated: id={}", id);
    }

    // ----------------------------------------------------------------- brands

    @Transactional
    @CacheEvict(cacheNames = CACHE_BRANDS, key = "'active'")
    public BrandResponse createBrand(BrandRequest r) {
        brands.findByNameIgnoreCase(r.getName()).ifPresent(x -> {
            throw new ConflictException("Brand already exists");
        });
        Brand saved = brands.save(Brand.builder()
                .name(r.getName().trim())
                .description(r.getDescription())
                .logoUrl(r.getLogoUrl())
                .build());
        log.info("Brand created: id={}, name={}", saved.getId(), saved.getName());
        return brandResponse(saved);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CACHE_BRANDS, key = "'active'"),
            @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, allEntries = true) // brand name is embedded in cached variants
    })
    public BrandResponse updateBrand(Long id, BrandRequest r) {
        Brand b = brand(id);
        brands.findByNameIgnoreCase(r.getName()).filter(x -> !x.getId().equals(id)).ifPresent(x -> {
            throw new ConflictException("Brand already exists");
        });
        b.setName(r.getName().trim());
        b.setDescription(r.getDescription());
        b.setLogoUrl(r.getLogoUrl());
        log.info("Brand updated: id={}", id);
        return brandResponse(b);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CACHE_BRANDS, key = "'active'"),
            @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, allEntries = true)
    })
    public void deactivateBrand(Long id) {
        brand(id).setActive(false);
        log.info("Brand deactivated: id={}", id);
    }

    // --------------------------------------------------------------- products

    @Transactional
    public ProductResponse createProduct(ProductRequest r) {
        Product p = products.save(Product.builder()
                .name(r.getName().trim())
                .description(r.getDescription())
                .category(category(r.getCategoryId()))
                .imageUrls(images(r.getImageUrls()))
                .build());
        log.info("Product created: id={}, name={}", p.getId(), p.getName());
        return productResponse(p);
    }

    @Transactional
    @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, key = "#id")
    public ProductResponse updateProduct(Long id, ProductRequest r) {
        Product p = product(id);
        p.setName(r.getName().trim());
        p.setDescription(r.getDescription());
        p.setCategory(category(r.getCategoryId()));
        p.setImageUrls(images(r.getImageUrls()));
        log.info("Product updated: id={}", id);
        return productResponse(p);
    }

    @Transactional
    @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, key = "#id")
    public void deactivateProduct(Long id) {
        product(id).setActive(false);
        log.info("Product deactivated: id={}", id);
    }

    // --------------------------------------------------------------- variants

    @Transactional
    @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, key = "#r.productId")
    public ProductVariantResponse createVariant(ProductVariantRequest r) {
        variants.findBySku(r.getSku().trim()).ifPresent(x -> {
            throw new ConflictException("SKU already exists");
        });
        validateDiscount(r.getPrice(), r.getDiscountPrice());
        ProductVariant.ProductVariantBuilder builder = ProductVariant.builder()
                .product(product(r.getProductId()))
                .brand(brand(r.getBrandId()))
                .sku(r.getSku().trim().toUpperCase())
                .price(r.getPrice())
                .discountPrice(r.getDiscountPrice())
                .specifications(r.getSpecifications())
                .unit(r.getUnit().trim())
                .size(r.getSize())
                .color(r.getColor())
                .weight(r.getWeight());
        if (r.getGstPercentage() != null) {
            builder.gstPercentage(r.getGstPercentage());
        }
        ProductVariant v = variants.save(builder.build());
        log.info("Variant created: id={}, sku={}, productId={}", v.getId(), v.getSku(), r.getProductId());
        events.publish("PRODUCT_VARIANT_CREATED", v);
        return variantResponse(v);
    }

    @Transactional
    // allEntries: the variant may be moved to another product, so both the old
    // and the new product's cached detail must go.
    @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, allEntries = true)
    public ProductVariantResponse updateVariant(Long id, ProductVariantRequest r) {
        ProductVariant v = variant(id);
        variants.findBySku(r.getSku().trim()).filter(x -> !x.getId().equals(id)).ifPresent(x -> {
            throw new ConflictException("SKU already exists");
        });
        validateDiscount(r.getPrice(), r.getDiscountPrice());
        v.setProduct(product(r.getProductId()));
        v.setBrand(brand(r.getBrandId()));
        v.setSku(r.getSku().trim().toUpperCase());
        v.setPrice(r.getPrice());
        v.setDiscountPrice(r.getDiscountPrice());
        if (r.getGstPercentage() != null) {
            v.setGstPercentage(r.getGstPercentage());
        }
        v.setSpecifications(r.getSpecifications());
        v.setUnit(r.getUnit().trim());
        v.setSize(r.getSize());
        v.setColor(r.getColor());
        v.setWeight(r.getWeight());
        log.info("Variant updated: id={}, sku={}", id, v.getSku());
        events.publish("PRODUCT_VARIANT_UPDATED", v);
        return variantResponse(v);
    }

    @Transactional
    @CacheEvict(cacheNames = CACHE_PRODUCT_DETAIL, allEntries = true)
    public void deactivateVariant(Long id) {
        ProductVariant v = variant(id);
        v.setStatus(ProductStatus.INACTIVE);
        log.info("Variant deactivated: id={}, sku={}", id, v.getSku());
        events.publish("PRODUCT_VARIANT_DEACTIVATED", v);
    }

    // ---------------------------------------------------------------- helpers

    private Product product(Long id) {
        return products.findById(id).orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
    }

    private Category category(Long id) {
        return categories.findById(id).filter(Category::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Active category not found: " + id));
    }

    private Brand brand(Long id) {
        return brands.findById(id).filter(Brand::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Active brand not found: " + id));
    }

    @Override
    public int resyncInventory() {
        List<ProductVariant> all = variants.findAll();
        for (ProductVariant v : all) {
            boolean sellable = v.getStatus() == ProductStatus.ACTIVE || v.getStatus() == ProductStatus.OUT_OF_STOCK;
            events.publish(sellable ? "PRODUCT_VARIANT_UPDATED" : "PRODUCT_VARIANT_DEACTIVATED", v);
        }
        log.info("Inventory resync: re-published catalog events for {} variant(s)", all.size());
        return all.size();
    }

    private ProductVariant variant(Long id) {
        return variants.findById(id).orElseThrow(() -> new ResourceNotFoundException("Variant not found: " + id));
    }

    private void validateDiscount(BigDecimal price, BigDecimal discountPrice) {
        if (discountPrice != null && discountPrice.compareTo(price) > 0) {
            throw new BadRequestException("Discount price cannot exceed the regular price");
        }
    }

    private List<String> images(List<String> urls) {
        return urls == null ? List.of() : List.copyOf(urls);
    }

    private ProductSummaryResponse summary(Product p, List<ProductVariant> activeVariants) {
        ProductVariant cheapest = activeVariants.stream()
                .min(java.util.Comparator.comparing(ProductServiceImpl::sellingPrice))
                .orElse(null);
        int maxDiscount = activeVariants.stream()
                .filter(v -> v.getDiscountPrice() != null && v.getPrice() != null && v.getPrice().signum() > 0)
                .mapToInt(v -> v.getPrice().subtract(v.getDiscountPrice())
                        .multiply(BigDecimal.valueOf(100))
                        .divide(v.getPrice(), 0, java.math.RoundingMode.DOWN).intValue())
                .max().orElse(0);
        List<ProductSummaryResponse.BrandChip> brandChips = activeVariants.stream()
                .map(ProductVariant::getBrand)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toMap(Brand::getId, b -> new ProductSummaryResponse.BrandChip(b.getId(), b.getName(), b.getLogoUrl()),
                        (a, b) -> a, java.util.LinkedHashMap::new))
                .values().stream().toList();
        List<ProductVariant> ordered = activeVariants.stream()
                .sorted(java.util.Comparator.comparing(ProductVariant::getId)).toList();
        return ProductSummaryResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .description(p.getDescription())
                .categoryId(p.getCategory().getId())
                .categoryName(p.getCategory().getName())
                .imageUrls(p.getImageUrls())
                .active(p.isActive())
                .variantCount(activeVariants.size())
                .lowestPrice(cheapest != null ? sellingPrice(cheapest) : null)
                .lowestPriceMrp(cheapest != null ? cheapest.getPrice() : null)
                .maxDiscountPercent(Math.max(0, maxDiscount))
                .brands(brandChips)
                .sizes(distinct(ordered.stream().map(ProductVariant::getSize).toList()))
                .colors(distinct(ordered.stream().map(ProductVariant::getColor).toList()))
                .build();
    }

    private static BigDecimal sellingPrice(ProductVariant v) {
        return v.getDiscountPrice() != null ? v.getDiscountPrice() : v.getPrice();
    }

    private static List<String> distinct(List<String> values) {
        return values.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
    }

    private ProductResponse productResponse(Product p) {
        return ProductResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .description(p.getDescription())
                .categoryId(p.getCategory().getId())
                .categoryName(p.getCategory().getName())
                .imageUrls(p.getImageUrls())
                .active(p.isActive())
                .createdAt(p.getCreatedAt())
                .variants(variants.findByProductIdAndStatus(p.getId(), ProductStatus.ACTIVE)
                        .stream().map(this::variantResponse).toList())
                .build();
    }

    private ProductVariantResponse variantResponse(ProductVariant v) {
        return ProductVariantResponse.builder()
                .id(v.getId())
                .productId(v.getProduct().getId())
                .productName(v.getProduct().getName())
                .brandId(v.getBrand().getId())
                .brandName(v.getBrand().getName())
                .sku(v.getSku())
                .price(v.getPrice())
                .discountPrice(v.getDiscountPrice())
                .effectivePrice(v.getDiscountPrice() != null ? v.getDiscountPrice() : v.getPrice())
                .gstPercentage(v.getGstPercentage())
                .specifications(v.getSpecifications())
                .unit(v.getUnit())
                .size(v.getSize())
                .color(v.getColor())
                .weight(v.getWeight())
                .status(v.getStatus().name())
                .createdAt(v.getCreatedAt())
                .build();
    }

    private CategoryResponse categoryResponse(Category c) {
        return CategoryResponse.builder()
                .id(c.getId())
                .name(c.getName())
                .description(c.getDescription())
                .imageUrl(c.getImageUrl())
                .active(c.isActive())
                .createdAt(c.getCreatedAt())
                .build();
    }

    private BrandResponse brandResponse(Brand b) {
        return BrandResponse.builder()
                .id(b.getId())
                .name(b.getName())
                .description(b.getDescription())
                .logoUrl(b.getLogoUrl())
                .active(b.isActive())
                .createdAt(b.getCreatedAt())
                .build();
    }
}
