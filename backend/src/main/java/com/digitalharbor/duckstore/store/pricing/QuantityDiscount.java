package com.digitalharbor.duckstore.store.pricing;

import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 20% off the base cost for orders of more than 100 units (exercise §3c.2). */
@Component
@Order(1)
class QuantityDiscount implements PriceAdjustment {

    private static final int THRESHOLD = 100;
    private static final BigDecimal RATE = new BigDecimal("0.20");

    @Override
    public Optional<BreakdownLine> apply(PricingContext context) {
        if (context.quantity() <= THRESHOLD) {
            return Optional.empty();
        }
        return Optional.of(new BreakdownLine(BreakdownLine.Code.QUANTITY_DISCOUNT,
                PriceAdjustment.percent(RATE) + " discount for more than " + THRESHOLD + " units",
                context.baseCost().multiply(RATE).negate()));
    }
}
