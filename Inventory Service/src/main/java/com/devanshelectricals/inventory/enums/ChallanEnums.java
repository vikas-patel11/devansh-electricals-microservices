package com.devanshelectricals.inventory.enums;

/** Enums for delivery challans, kept together. */
public final class ChallanEnums {

    private ChallanEnums() {
    }

    /** Which way the goods move. */
    public enum Direction {
        /** Goods leave the shop (to a customer, repairer, job worker, branch...). */
        OUTWARD,
        /** Goods arrive at the shop (supplier's challan, goods coming back...). */
        INWARD
    }

    /** Why the goods move without (or before) a tax invoice — GST Rule 55 cases plus common shop uses. */
    public enum Purpose {
        /** Goods delivered now, bill raised later (e.g. monthly bill for a contractor). */
        SUPPLY,
        /** Customer keeps what they like and returns the rest. */
        SALE_ON_APPROVAL,
        /** Sent for repair or service, expected back. */
        REPAIR,
        /** Sent to a job worker (cutting, assembly...), expected back. */
        JOB_WORK,
        /** Moved to another branch or godown of the same business. */
        STOCK_TRANSFER,
        /** For demonstration, display or an exhibition. */
        DEMO,
        /** Free or returnable sample. */
        SAMPLE,
        /** Goods sent back to the supplier. */
        RETURN_TO_SUPPLIER,
        OTHER
    }

    public enum Status {
        ISSUED,
        /** Some returnable goods came back. */
        PARTIALLY_RETURNED,
        /** All returnable goods came back. */
        RETURNED,
        /** Converted into a bill (offline sale). */
        BILLED,
        CANCELLED
    }
}
