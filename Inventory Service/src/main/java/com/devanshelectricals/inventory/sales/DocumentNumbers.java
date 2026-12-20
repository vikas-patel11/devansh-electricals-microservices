package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.inventory.entity.DocumentCounter;
import com.devanshelectricals.inventory.repository.DocumentCounterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Hands out GST-style document numbers: PREFIX/YY-YY/00001, restarting every
 * Indian financial year (April to March). Runs inside the caller's
 * transaction, so a bill that fails and rolls back also gives its number
 * back — the series stays gap-free.
 */
@Component
@RequiredArgsConstructor
public class DocumentNumbers {

    private final DocumentCounterRepository counters;

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(String prefix, LocalDate date) {
        String series = prefix + "/" + financialYear(date);
        counters.createIfMissing(series);
        DocumentCounter c = counters.findForUpdate(series).orElseThrow();
        c.setLastNumber(c.getLastNumber() + 1);
        counters.save(c);
        return series + "/" + String.format("%05d", c.getLastNumber());
    }

    /** "26-27" for any date from 1 April 2026 to 31 March 2027. */
    public static String financialYear(LocalDate date) {
        int start = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
        return String.format("%02d-%02d", start % 100, (start + 1) % 100);
    }
}
