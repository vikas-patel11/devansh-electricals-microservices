package com.devanshelectricals.rental.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Owner dashboard and report payloads. */
public final class ReportResponses {

    private ReportResponses() {
    }

    public record Dashboard(
            LocalDate asOf,
            long totalUnits, long occupiedUnits, long noticeUnits, long vacantUnits, long maintenanceUnits,
            BigDecimal occupancyPercent,
            BigDecimal monthlyRentRoll,
            BigDecimal billedThisMonth, BigDecimal collectedThisMonth,
            BigDecimal outstanding, BigDecimal overdue, long overdueInvoices,
            BigDecimal advances, BigDecimal depositsHeld,
            List<LeaseAlert> expiringSoon,
            List<LeaseAlert> endedNeedsAction,
            List<DueRow> topDues,
            List<UpcomingDue> dueThisWeek
    ) {
    }

    public record LeaseAlert(
            Long leaseId, String leaseNumber, String tenantName, String unitNumber, String propertyName,
            LocalDate endDate, long days, BigDecimal monthlyRent
    ) {
    }

    public record UpcomingDue(
            Long invoiceId, String invoiceNumber, Long leaseId, String tenantName, String unitNumber,
            LocalDate dueDate, BigDecimal balance
    ) {
    }

    /** Arrears for one lease with ageing by days past due. */
    public record DueRow(
            Long leaseId, String leaseNumber, String leaseStatus, Long tenantId, String tenantName, String tenantPhone,
            String unitNumber, String propertyName, BigDecimal outstanding,
            BigDecimal notYetDue, BigDecimal days0to30, BigDecimal days31to60, BigDecimal days61to90, BigDecimal over90,
            LocalDate oldestDueDate, LocalDate lastPaymentOn, int openInvoices
    ) {
    }

    public record OutstandingReport(
            LocalDate asOf, BigDecimal total, BigDecimal notYetDue, BigDecimal days0to30, BigDecimal days31to60,
            BigDecimal days61to90, BigDecimal over90, List<DueRow> rows
    ) {
    }

    public record CollectionPeriodRow(String period, BigDecimal amount, long payments) {
    }

    public record CollectionReport(
            LocalDate from, LocalDate to, BigDecimal total, long payments,
            Map<String, BigDecimal> byMode, List<CollectionPeriodRow> byMonth, List<CollectionPeriodRow> byProperty
    ) {
    }

    public record UnitIncomeRow(
            Long unitId, String unitNumber, String propertyName, String status, String currentTenant,
            BigDecimal billed, BigDecimal collected, BigDecimal outstanding
    ) {
    }

    public record UnitIncomeReport(
            LocalDate from, LocalDate to, BigDecimal billed, BigDecimal collected, BigDecimal outstanding,
            List<UnitIncomeRow> rows
    ) {
    }

    public record DepositRow(
            Long leaseId, String leaseNumber, String leaseStatus, String tenantName, String unitNumber,
            String propertyName, BigDecimal agreed, BigDecimal held, BigDecimal pendingToCollect,
            BigDecimal refunded, BigDecimal deductedOrAdjusted
    ) {
    }

    public record DepositReport(
            BigDecimal totalAgreed, BigDecimal totalHeld, BigDecimal totalPending, BigDecimal totalRefunded,
            List<DepositRow> rows
    ) {
    }

    public record ReminderRunResult(int dueSoon, int overdue, int leaseExpiring) {
    }
}
