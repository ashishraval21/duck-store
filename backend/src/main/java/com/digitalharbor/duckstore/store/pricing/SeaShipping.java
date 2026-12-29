package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/** Flat USD 400 per order (exercise §3c.10). */
@Component
class SeaShipping implements ShippingCharge {

    private static final BigDecimal FLAT = BigDecimal.valueOf(400);

    @Override
    public ShippingMode mode() {
        return ShippingMode.SEA;
    }

    @Override
    public List<BreakdownLine> lines(int quantity) {
        return List.of(new BreakdownLine(BreakdownLine.Code.SHIPPING, "Sea shipping, flat USD " + FLAT, FLAT));
    }
}
