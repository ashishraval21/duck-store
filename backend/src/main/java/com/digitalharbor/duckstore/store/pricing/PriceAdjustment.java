package com.digitalharbor.duckstore.store.pricing;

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
}
