package com.devanshelectricals.product.repository;

import com.devanshelectricals.product.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    // Catalog search is implemented with Specifications (see ProductService.search).

    /** Active products per category: [categoryId, count] */
    @Query("SELECT p.category.id, COUNT(p) FROM Product p WHERE p.active = true GROUP BY p.category.id")
    List<Object[]> activeCountsByCategory();
}
