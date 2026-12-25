package com.digitalharbor.duckstore.warehouse.api;

import com.digitalharbor.duckstore.common.Labels;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Duck sizes. JSON uses the labels of the exercise ({@code "XLarge"}); input is case-insensitive. */
public enum Size {
    XLARGE("XLarge"), LARGE("Large"), MEDIUM("Medium"), SMALL("Small"), XSMALL("XSmall");

    private final String label;

    Size(String label) {
        this.label = label;
    }

    @JsonCreator
    static Size fromLabel(String value) {
        return Labels.parse(values(), value, "size");
    }

    /**
     * @return the public label, for example {@code XLarge}
     */
    @JsonValue
    @Override
    public String toString() {
        return label;
    }
}
