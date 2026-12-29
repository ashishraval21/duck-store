package com.digitalharbor.duckstore.warehouse.dto;

import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.Size;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Stock to add. More than two decimals are rejected rather than rounded, because rounding could
 * merge two ducks the caller considers differently priced.
 *
 * @param color    duck color
 * @param size     duck size
 * @param price    unit price in USD
 * @param quantity units to add, at least one
 */
public record AddDuckRequest(
        @NotNull Color color,
        @NotNull Size size,
        @NotNull @DecimalMin("0.01") @DecimalMax(DuckLimits.MAX_PRICE) @Digits(integer = 10, fraction = 2)
        BigDecimal price,
        @NotNull @Min(1) @Max(DuckLimits.MAX_ADDED_QUANTITY) Integer quantity) {

    /** Normalises the price before it is validated. */
    public AddDuckRequest {
        price = DuckLimits.withoutExtraZeros(price);
    }
}
