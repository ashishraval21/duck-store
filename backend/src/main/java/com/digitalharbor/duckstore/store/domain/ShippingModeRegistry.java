package com.digitalharbor.duckstore.store.domain;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/** Indexes strategies by shipping mode and refuses incomplete or ambiguous sets. */
public final class ShippingModeRegistry {

    private ShippingModeRegistry() {
    }

    /**
     * @param strategies one strategy per shipping mode
     * @param modeOf     tells which mode a strategy serves
     * @param <T>        strategy type
     * @return the strategies keyed by mode
     * @throws IllegalStateException if a mode has no strategy or more than one, which stops start-up
     */
    public static <T> Map<ShippingMode, T> index(Collection<T> strategies, Function<T, ShippingMode> modeOf) {
        Map<ShippingMode, T> byMode = new EnumMap<>(ShippingMode.class);
        for (T strategy : strategies) {
            if (byMode.put(modeOf.apply(strategy), strategy) != null) {
                throw new IllegalStateException("Two strategies for shipping mode " + modeOf.apply(strategy));
            }
        }
        if (byMode.size() != ShippingMode.values().length) {
            throw new IllegalStateException("Missing strategy: only " + byMode.keySet() + " are covered");
        }
        return byMode;
    }
}
