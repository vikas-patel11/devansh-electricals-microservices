package com.devanshelectricals.inventory.config;

import com.devanshelectricals.inventory.enums.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Hibernate creates a CHECK constraint listing an enum's values when it first
 * creates a table, but {@code ddl-auto: update} never revises it, so a newly
 * added enum value would be rejected by the database on an existing install.
 * On startup this rebuilds each enum column's constraint from the enum as it
 * is now. Idempotent and cheap (a couple of small DDL statements per column).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockMovementTypeConstraintSync implements ApplicationRunner {

    private record EnumColumn(String table, String column, Class<? extends Enum<?>> type) {
    }

    private static final List<EnumColumn> COLUMNS = List.of(
            new EnumColumn("stock_movements", "type", StockMovementType.class),
            new EnumColumn("sale_entries", "channel", SalesChannel.class),
            new EnumColumn("offline_sales", "payment_mode", PaymentMode.class),
            new EnumColumn("offline_sales", "status", OfflineSaleStatus.class),
            new EnumColumn("sale_returns", "refund_mode", RefundMode.class),
            new EnumColumn("parties", "type", PartyType.class),
            new EnumColumn("account_entries", "type", AccountEntryType.class),
            new EnumColumn("challans", "direction", ChallanEnums.Direction.class),
            new EnumColumn("challans", "purpose", ChallanEnums.Purpose.class),
            new EnumColumn("challans", "status", ChallanEnums.Status.class),
            new EnumColumn("challans", "party_type", PartyType.class)
    );

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        for (EnumColumn c : COLUMNS) {
            String constraint = c.table() + "_" + c.column() + "_check";
            // Enum constant names are Java identifiers, so they are safe to inline in SQL.
            String allowed = Arrays.stream(c.type().getEnumConstants())
                    .map(e -> "'" + e.name() + "'")
                    .collect(Collectors.joining(", "));
            try {
                jdbc.execute("ALTER TABLE IF EXISTS " + c.table() + " DROP CONSTRAINT IF EXISTS " + constraint);
                jdbc.execute("ALTER TABLE IF EXISTS " + c.table() + " ADD CONSTRAINT " + constraint
                        + " CHECK (" + c.column() + " IN (" + allowed + "))");
            } catch (Exception ex) {
                log.warn("Could not sync {} — new {} values may be rejected by the database", constraint, c.type().getSimpleName(), ex);
            }
        }
    }
}
