package com.devanshelectricals.rental.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "rental_unit_electricity_bills")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ElectricityBill {
    @Id
    private UUID id;

    @Column(nullable = false)
    private Long unitId;

    @Column(nullable = false)
    private UUID entryId;

    @Column(nullable = false, length = 160)
    private String fileName;

    @Column(nullable = false, length = 40)
    private String contentType;

    @JdbcTypeCode(SqlTypes.LONGVARBINARY)
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] content;
}
