package com.digitalharbor.duckstore.store.pricing;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * A percentage discount or surcharge. Implementations calculate against
 * {@link PricingContext#baseCost()} only, so they are independent of each other and never compound.
 */
public interface PriceAdjustment {

    /**
     * @param context order being priced
     * @return the signed, unrounded line, or empty if the rule does not apply
     */
    Optional<BreakdownLine> apply(PricingContext context);

    /**
     * Descriptions are built from the rates, so that the text cannot differ from what is charged.
     *
     * @param rate a fraction, for example 0.05
     * @return the rate as text, for example {@code 5%}
     */
    static String percent(BigDecimal rate) {
        return rate.movePointRight(2).stripTrailingZeros().toPlainString() + "%";
    }
}
