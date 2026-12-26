package com.devanshelectricals.rental.enums;

/** TDS = tax the tenant deducted under section 194-I, credited against rent. DEPOSIT_ADJUSTMENT is created internally when part of the security deposit is used for dues. */
public enum PaymentMode {
    CASH, UPI, BANK_TRANSFER, CHEQUE, TDS, DEPOSIT_ADJUSTMENT
}
