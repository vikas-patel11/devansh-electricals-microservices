package com.devanshelectricals.order.entity;

public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    /** Exhausted its retry budget — needs manual/admin attention; the poller stops retrying it. */
    FAILED
}
