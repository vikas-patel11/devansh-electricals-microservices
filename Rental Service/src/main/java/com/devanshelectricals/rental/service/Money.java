package com.devanshelectricals.rental.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Rupee arithmetic helpers: everything is stored at 2 decimals. */
public final class Money {

    private Money() {
    }

    public static final BigDecimal HUNDRED = new BigDecimal("100");

    public static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2) : v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Rounded to the whole rupee (late fees and escalated rent). */
    public static BigDecimal rupees(BigDecimal v) {
        return v.setScale(0, RoundingMode.HALF_UP).setScale(2);
    }

    public static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal min(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    public static boolean positive(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    public static String plain(BigDecimal v) {
        return nz(v).toPlainString();
    }
}
