package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/** USD 10 per unit (exercise §3c.11). */
@Component
class LandShipping implements ShippingCharge {

    private static final BigDecimal PER_UNIT = BigDecimal.valueOf(10);

    @Override
    public ShippingMode mode() {
        return ShippingMode.LAND;
    }

    @Override
    public List<BreakdownLine> lines(int quantity) {
        return List.of(new BreakdownLine(BreakdownLine.Code.SHIPPING, "Land shipping, USD " + PER_UNIT + " per unit",
                PER_UNIT.multiply(BigDecimal.valueOf(quantity))));
    }
}
