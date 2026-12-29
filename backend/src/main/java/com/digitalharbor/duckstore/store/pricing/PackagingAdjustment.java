package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.PackageType;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Wood +5%, plastic +10%, cardboard -1% of the base cost (exercise §3c.3-5). */
@Component
@Order(2)
class PackagingAdjustment implements PriceAdjustment {

    private static final Map<PackageType, BigDecimal> RATES = new EnumMap<>(Map.of(
            PackageType.WOOD, new BigDecimal("0.05"),
            PackageType.PLASTIC, new BigDecimal("0.10"),
            PackageType.CARDBOARD, new BigDecimal("-0.01")));

    @Override
    public Optional<BreakdownLine> apply(PricingContext context) {
        BigDecimal rate = RATES.get(context.packageType());
        String sign = rate.signum() > 0 ? "+" : "";
        return Optional.of(new BreakdownLine(BreakdownLine.Code.PACKAGING,
                context.packageType() + " package " + sign + PriceAdjustment.percent(rate),
                context.baseCost().multiply(rate)));
    }
}
