package com.devanshelectricals.cart.client;

/** Distinguishes "confirmed gone" (safe to drop from the cart) from "couldn't check" (keep the cached line, just flag it). */
public record VariantLookupResult(Status status, VariantSnapshot snapshot) {

    public enum Status { FOUND, NOT_FOUND, UNAVAILABLE }

    public static VariantLookupResult found(VariantSnapshot snapshot) {
        return new VariantLookupResult(Status.FOUND, snapshot);
    }

    public static VariantLookupResult notFound() {
        return new VariantLookupResult(Status.NOT_FOUND, null);
    }

    public static VariantLookupResult unavailable() {
        return new VariantLookupResult(Status.UNAVAILABLE, null);
    }
}
