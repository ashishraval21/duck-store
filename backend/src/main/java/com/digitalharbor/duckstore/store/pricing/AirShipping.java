package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * USD 30 per unit; above 1000 units the air charge (not the product cost) is reduced by 15%
 * (exercise §3c.12).
 */
@Component
class AirShipping implements ShippingCharge {

    private static final BigDecimal PER_UNIT = BigDecimal.valueOf(30);
    private static final int DISCOUNT_THRESHOLD = 1000;
    private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.15");

    @Override
    public ShippingMode mode() {
        return ShippingMode.AIR;
    }

    @Override
    public List<BreakdownLine> lines(int quantity) {
        BigDecimal charge = PER_UNIT.multiply(BigDecimal.valueOf(quantity));
        List<BreakdownLine> lines = new ArrayList<>();
        lines.add(new BreakdownLine(BreakdownLine.Code.SHIPPING, "Air shipping, USD " + PER_UNIT + " per unit",
                charge));
        if (quantity > DISCOUNT_THRESHOLD) {
            lines.add(new BreakdownLine(BreakdownLine.Code.AIR_SHIPPING_DISCOUNT,
                    PriceAdjustment.percent(DISCOUNT_RATE) + " off air shipping for more than " + DISCOUNT_THRESHOLD
                            + " units",
                    charge.multiply(DISCOUNT_RATE).negate()));
        }
        return lines;
    }
}
