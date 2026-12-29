package com.digitalharbor.duckstore.warehouse.dto;

import java.math.BigDecimal;

/** Input limits shared by the request DTOs. */
final class DuckLimits {

    /** Most units one add may bring; accumulated overflow is handled separately. */
    static final int MAX_ADDED_QUANTITY = 1_000_000_000;

    /** Most units one duck may hold: whatever adds can accumulate, an edit must accept too. */
    static final int MAX_STOCK = Integer.MAX_VALUE;

    /**
     * The largest value of the NUMERIC(12,2) column. Needed besides {@code @Digits}, whose digit
     * count overflows for exponents near the int limit and lets them through.
     */
    static final String MAX_PRICE = "9999999999.99";

    private DuckLimits() {
    }

    /** {@code 3.000} is the same amount as {@code 3}, so it is not "too many decimals". */
    static BigDecimal withoutExtraZeros(BigDecimal price) {
        if (price == null || price.scale() <= 2) {
            return price;
        }
        BigDecimal stripped = price.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
