package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.inventory.entity.CashDay;
import com.devanshelectricals.inventory.entity.CashMovement;
import com.devanshelectricals.inventory.repository.CashDayRepository;
import com.devanshelectricals.inventory.repository.CashMovementRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"})
class CashPersistenceTest {
    @Autowired private CashDayRepository days;
    @Autowired private CashMovementRepository movements;

    @Test
    void savesDayAndMovementForTheBusinessDate() {
        LocalDate date = LocalDate.of(2026, 1, 5);
        CashDay day = days.saveAndFlush(CashDay.builder().businessDate(date).openingCash(new BigDecimal("100")).build());
        movements.saveAndFlush(CashMovement.builder().businessDate(date).direction(CashMovement.Direction.OUT)
                .amount(new BigDecimal("25")).reason("Expense").build());
        assertNotNull(day.getVersion());
        assertEquals(0, days.findByBusinessDate(date).orElseThrow().getOpeningCash().compareTo(new BigDecimal("100")));
        assertEquals(1, movements.findByBusinessDateOrderByIdDesc(date).size());
        assertTrue(movements.findByBusinessDateOrderByIdDesc(date.plusDays(1)).isEmpty());
    }
}
