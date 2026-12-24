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

    private record Rule(BigDecimal rate, String description) {
    }

    private static final Map<PackageType, Rule> RULES = new EnumMap<>(Map.of(
            PackageType.WOOD, new Rule(new BigDecimal("0.05"), "Wood package +5%"),
            PackageType.PLASTIC, new Rule(new BigDecimal("0.10"), "Plastic package +10%"),
            PackageType.CARDBOARD, new Rule(new BigDecimal("-0.01"), "Cardboard package -1%")));

    @Override
    public Optional<BreakdownLine> apply(PricingContext context) {
        Rule rule = RULES.get(context.packageType());
        return Optional.of(new BreakdownLine(BreakdownLine.Code.PACKAGING, rule.description(),
                context.baseCost().multiply(rule.rate())));
    }
}
