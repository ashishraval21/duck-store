package com.digitalharbor.duckstore.warehouse.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * The only warehouse capability other modules may use. It keeps the store module independent of
 * how inventory is stored.
 */
public interface DuckPriceCatalog {

    /**
     * Lists the prices at which a duck is currently on sale: active records with stock left.
     * Deleted and sold-out records are ignored.
     *
     * @param color duck color
     * @param size  duck size
     * @return distinct unit prices in ascending order; empty if the duck is not available
     */
    List<BigDecimal> availablePrices(Color color, Size size);
}
