package com.devanshelectricals.rental.enums;

/** RECEIVED / TRANSFER_IN increase the deposit held; everything else decreases it. */
public enum DepositTxnType {
    RECEIVED, TRANSFER_IN, DEDUCTION, ADJUSTED_TO_RENT, REFUNDED, FORFEITED, TRANSFER_OUT
}
