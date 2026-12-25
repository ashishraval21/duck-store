package com.digitalharbor.duckstore.warehouse.api;

import com.digitalharbor.duckstore.common.Labels;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Duck colors. JSON uses the labels of the exercise ({@code "Red"}); input is case-insensitive. */
public enum Color {
    RED("Red"), GREEN("Green"), YELLOW("Yellow"), BLACK("Black");

    private final String label;

    Color(String label) {
        this.label = label;
    }

    @JsonCreator
    static Color fromLabel(String value) {
        return Labels.parse(values(), value, "color");
    }

    /**
     * @return the public label, for example {@code Red}
     */
    @JsonValue
    @Override
    public String toString() {
        return label;
    }
}
