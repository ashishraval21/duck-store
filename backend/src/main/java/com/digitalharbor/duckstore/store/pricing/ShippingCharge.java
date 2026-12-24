package com.digitalharbor.duckstore.store.pricing;

import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.util.List;

/** The freight charge of one shipping mode. Independent of the product cost. */
public interface ShippingCharge {

    /**
     * @return the shipping mode this charge serves
     */
    ShippingMode mode();

    /**
     * @param quantity units shipped
     * @return the unrounded charge and any discount on it
     */
    List<BreakdownLine> lines(int quantity);
}
