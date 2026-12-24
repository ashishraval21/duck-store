package com.digitalharbor.duckstore.store.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;

/** Shipping mode of an order. */
public enum ShippingMode {
    LAND("Land"), AIR("Air"), SEA("Sea");

    private final String label;

    ShippingMode(String label) {
        this.label = label;
    }

    @JsonCreator
    static ShippingMode fromLabel(String value) {
        return Arrays.stream(values())
                .filter(m -> m.label.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown shipping mode"));
    }

    /**
     * @return the label used in the API
     */
    @JsonValue
    @Override
    public String toString() {
        return label;
    }
}
