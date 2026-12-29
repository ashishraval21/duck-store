package com.digitalharbor.duckstore.warehouse.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * The editable attributes of a duck. Color and size are absent on purpose: sending them is an
 * error, not something silently ignored.
 *
 * @param price    new unit price in USD
 * @param quantity new stock level; zero means sold out
 * @param version  version the caller last read, used to detect concurrent changes
 */
public record UpdateDuckRequest(
        @NotNull @DecimalMin("0.01") @DecimalMax(DuckLimits.MAX_PRICE) @Digits(integer = 10, fraction = 2)
        BigDecimal price,
        @NotNull @Min(0) @Max(DuckLimits.MAX_STOCK) Integer quantity,
        @NotNull Long version) {

    /** Normalises the price before it is validated. */
    public UpdateDuckRequest {
        price = DuckLimits.withoutExtraZeros(price);
    }
}
