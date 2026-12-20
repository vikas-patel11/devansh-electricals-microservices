package com.devanshelectricals.inventory.sales;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;

/** The shop's calendar and money rounding, in one place. */
public final class BusinessClock {

    /** Business dates (which day a sale "belongs to") are in Indian time regardless of the server's zone. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private BusinessClock() {
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static BigDecimal money(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal orZero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
