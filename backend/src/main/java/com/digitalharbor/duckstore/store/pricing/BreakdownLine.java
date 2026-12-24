package com.digitalharbor.duckstore.store.pricing;

import java.math.BigDecimal;

/**
 * One signed component of a price: discounts are negative.
 *
 * @param code        stable machine-readable kind
 * @param description explanation for people
 * @param amount      amount in USD
 */
public record BreakdownLine(Code code, String description, BigDecimal amount) {

    /** Kinds of breakdown line. */
    public enum Code {
        BASE_COST,
        QUANTITY_DISCOUNT,
        PACKAGING,
        DESTINATION,
        SHIPPING,
        AIR_SHIPPING_DISCOUNT,
        ROUNDING
    }
}
