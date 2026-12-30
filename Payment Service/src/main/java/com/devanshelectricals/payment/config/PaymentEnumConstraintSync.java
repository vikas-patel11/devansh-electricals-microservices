package com.devanshelectricals.payment.config;

import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.payment.enums.PaymentProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * {@code ddl-auto: update} never revises the CHECK constraint Hibernate created
 * for an enum column, so an existing database would reject a newly added value
 * such as {@code MANUAL}. Same approach as Inventory Service: rebuild on startup.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEnumConstraintSync implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        sync("provider", PaymentProvider.class);
        sync("payment_method", PaymentMethod.class);
    }

    private void sync(String column, Class<? extends Enum<?>> type) {
        String constraint = "payments_" + column + "_check";
        // Enum constant names are Java identifiers, so they are safe to inline in SQL.
        String allowed = Arrays.stream(type.getEnumConstants())
                .map(e -> "'" + e.name() + "'")
                .collect(Collectors.joining(", "));
        try {
            jdbc.execute("ALTER TABLE IF EXISTS payments DROP CONSTRAINT IF EXISTS " + constraint);
            jdbc.execute("ALTER TABLE IF EXISTS payments ADD CONSTRAINT " + constraint
                    + " CHECK (" + column + " IN (" + allowed + "))");
        } catch (Exception ex) {
            log.warn("Could not sync {} — new {} values may be rejected by the database", constraint, type.getSimpleName(), ex);
        }
    }
}
