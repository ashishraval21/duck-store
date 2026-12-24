package com.digitalharbor.duckstore.store.pricing;

import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Destination surcharge on the base cost (exercise §3c.6-9). */
@Component
@Order(3)
class DestinationAdjustment implements PriceAdjustment {

    @Override
    public Optional<BreakdownLine> apply(PricingContext context) {
        var destination = context.destination();
        String percent = destination.surchargeRate().movePointRight(2).stripTrailingZeros().toPlainString();
        return Optional.of(new BreakdownLine(BreakdownLine.Code.DESTINATION,
                "Destination " + destination.name() + " +" + percent + "%",
                context.baseCost().multiply(destination.surchargeRate())));
    }
}
