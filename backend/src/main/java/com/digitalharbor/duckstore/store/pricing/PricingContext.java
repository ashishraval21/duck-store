package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.Destination;
import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.math.BigDecimal;

/**
 * Everything the price of an order depends on.
 *
 * @param unitPrice    warehouse unit price in USD
 * @param quantity     units ordered, positive
 * @param packageType  package the ducks ship in
 * @param destination  destination category
 * @param shippingMode how the order travels
 */
public record PricingContext(BigDecimal unitPrice, int quantity, PackageType packageType,
        Destination destination, ShippingMode shippingMode) {

    /**
     * @return quantity × unit price: the "total cost" that every percentage in the exercise refers to
     */
    public BigDecimal baseCost() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
