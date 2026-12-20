package com.devanshelectricals.inventory.enums;

/** Whose account a ledger entry belongs to. */
public enum PartyType {
    /** A shop customer with an account (udhaar / khata). Balance > 0 means the customer owes the shop. */
    CUSTOMER,
    /** A supplier. Balance > 0 means the shop owes the supplier. */
    SUPPLIER
}
