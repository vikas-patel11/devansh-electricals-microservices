package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Gap-free serial numbers per document series and financial year, as GST
 * invoices require, e.g. key "INV/26-27" → 1, 2, 3 ... Rows are locked while
 * a number is taken, so two counters never hand out the same number.
 */
@Entity
@Table(name = "document_counters")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DocumentCounter {

    @Id
    @Column(length = 40)
    private String seriesKey;

    @Column(nullable = false)
    private long lastNumber;
}
