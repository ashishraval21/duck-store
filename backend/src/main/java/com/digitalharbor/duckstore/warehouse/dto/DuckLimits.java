package com.digitalharbor.duckstore.warehouse.dto;

import java.math.BigDecimal;

/** Input limits shared by the request DTOs. */
final class DuckLimits {

    /** Keeps single values well inside the INTEGER column; accumulated overflow is handled separately. */
    static final int MAX_QUANTITY = 1_000_000_000;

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
