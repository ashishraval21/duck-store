package com.digitalharbor.duckstore.store.dto;

import com.digitalharbor.duckstore.store.domain.ShippingMode;
import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.Size;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * An order to price. It carries no price: that comes from the warehouse.
 *
 * @param color              duck color
 * @param size               duck size
 * @param quantity           units ordered
 * @param destinationCountry country name or code
 * @param shippingMode       Land, Air or Sea
 */
public record OrderPriceRequest(
        @NotNull Color color,
        @NotNull Size size,
        @NotNull @Min(1) @Max(1_000_000_000) Integer quantity,
        @NotBlank @jakarta.validation.constraints.Size(max = 100) String destinationCountry,
        @NotNull ShippingMode shippingMode) {
}
