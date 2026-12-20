package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.inventory.repository.SaleEntryRepository;
import com.devanshelectricals.inventory.sales.BusinessClock;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/**
 * Public, read-only: which products are selling best (online + shop), for
 * "Bestseller" tags on the storefront. Exposes ranks only, never quantities,
 * revenue or profit.
 */
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Tag(name = "Best sellers", description = "Public best-seller ranks for storefront badges")
public class BestSellerController {

    /** A product shows a tag when it ranks this high overall or within its category. */
    private static final int OVERALL_TOP = 10;
    private static final int CATEGORY_TOP = 3;

    private final SaleEntryRepository sales;

    public record BestSeller(Long productId, String categoryName, int overallRank, int categoryRank) {
    }

    @GetMapping(value = "/best-sellers", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Best-selling products of the last N days (ranks only)")
    @Transactional(readOnly = true)
    public ApiResponse<List<BestSeller>> bestSellers(@RequestParam(defaultValue = "90") int days) {
        int window = Math.min(365, Math.max(7, days));
        record Row(Long productId, String category, long units) {
        }
        List<Row> rows = sales.unitsByProductSince(BusinessClock.today().minusDays(window - 1L)).stream()
                .map(r -> new Row(((Number) r[0]).longValue(), (String) r[1], ((Number) r[2]).longValue()))
                .filter(r -> r.units() > 0)
                .sorted(Comparator.comparingLong(Row::units).reversed().thenComparing(Row::productId))
                .toList();

        Map<String, Integer> seenInCategory = new HashMap<>();
        List<BestSeller> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int categoryRank = seenInCategory.merge(r.category() == null ? "" : r.category(), 1, Integer::sum);
            int overallRank = i + 1;
            if (overallRank <= OVERALL_TOP || categoryRank <= CATEGORY_TOP) {
                out.add(new BestSeller(r.productId(), r.category(), overallRank, categoryRank));
            }
        }
        return ApiResponse.success("Best sellers", out);
    }
}
