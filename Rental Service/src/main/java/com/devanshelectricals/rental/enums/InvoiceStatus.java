package com.devanshelectricals.rental.enums;

/** OVERDUE = unpaid balance past due date + grace days. */
public enum InvoiceStatus {
    DUE, PARTIALLY_PAID, OVERDUE, PAID, CANCELLED
}
