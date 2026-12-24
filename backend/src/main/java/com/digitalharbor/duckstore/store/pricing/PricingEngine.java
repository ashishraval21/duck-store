package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.ShippingMode;
import com.digitalharbor.duckstore.store.domain.ShippingModeRegistry;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Composes the price of an order: base cost, then each percentage adjustment, then shipping.
 * Pure calculation with no web or database dependency, and deterministic for a given context.
 */
@Component
public class PricingEngine {

    private final List<PriceAdjustment> adjustments;
    private final Map<ShippingMode, ShippingCharge> shippingCharges;

    /**
     * @param adjustments     percentage rules, in the order they should be listed
     * @param shippingCharges exactly one charge per shipping mode
     */
    public PricingEngine(List<PriceAdjustment> adjustments, List<ShippingCharge> shippingCharges) {
        this.adjustments = List.copyOf(adjustments);
        this.shippingCharges = ShippingModeRegistry.index(shippingCharges, ShippingCharge::mode);
    }

    /**
     * @param context order facts
     * @return total and breakdown
     */
    public Quote price(PricingContext context) {
        List<BreakdownLine> exact = new ArrayList<>();
        exact.add(new BreakdownLine(BreakdownLine.Code.BASE_COST, "Quantity × unit price", context.baseCost()));
        adjustments.stream()
                .map(rule -> rule.apply(context))
                .flatMap(Optional::stream)
                .forEach(exact::add);
        exact.addAll(shippingCharges.get(context.shippingMode()).lines(context.quantity()));
        return roundToCents(exact);
    }

    /**
     * Rounds the total once, from the exact amounts. Lines are rounded only for display; if their
     * sum then differs from the total, the difference is shown as its own line so the breakdown
     * always adds up.
     */
    private Quote roundToCents(List<BreakdownLine> exact) {
        BigDecimal total = cents(exact.stream().map(BreakdownLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
        List<BreakdownLine> lines = new ArrayList<>(exact.stream()
                .map(line -> new BreakdownLine(line.code(), line.description(), cents(line.amount())))
                .toList());
        BigDecimal shown = lines.stream().map(BreakdownLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal difference = total.subtract(shown);
        if (difference.signum() != 0) {
            lines.add(new BreakdownLine(BreakdownLine.Code.ROUNDING, "Rounding to cents", difference));
        }
        return new Quote(total, List.copyOf(lines));
    }

    private static BigDecimal cents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
