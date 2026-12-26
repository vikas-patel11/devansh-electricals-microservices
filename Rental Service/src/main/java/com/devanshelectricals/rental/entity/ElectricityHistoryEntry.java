package com.devanshelectricals.rental.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ElectricityHistoryEntry {
    @Column(nullable = false, length = 60)
    private String accountNumber;

    @Column(length = 160)
    private String previousName;

    @Column(length = 160)
    private String newName;

    private LocalDate changedOn;

    @Column(length = 120)
    private String provider;

    private UUID entryId;
}
