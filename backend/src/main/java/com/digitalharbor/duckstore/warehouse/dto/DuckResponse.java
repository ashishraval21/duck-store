package com.digitalharbor.duckstore.warehouse.dto;

import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.Size;
import com.digitalharbor.duckstore.warehouse.entity.Duck;
import java.math.BigDecimal;

/**
 * A duck as exposed by the API. The deleted flag is omitted because deleted ducks are never
 * returned.
 *
 * @param id       stable identifier
 * @param color    color
 * @param size     size
 * @param price    unit price in USD
 * @param quantity units in stock
 * @param version  to be sent back on update
 */
public record DuckResponse(Long id, Color color, Size size, BigDecimal price, int quantity, long version) {

    /**
     * @param duck persistent duck
     * @return its API representation
     */
    public static DuckResponse from(Duck duck) {
        return new DuckResponse(duck.getId(), duck.getColor(), duck.getSize(),
                duck.getPrice().setScale(2), duck.getQuantity(), duck.getVersion());
    }
}
