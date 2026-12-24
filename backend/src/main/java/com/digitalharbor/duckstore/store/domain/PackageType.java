package com.digitalharbor.duckstore.store.domain;

import com.fasterxml.jackson.annotation.JsonValue;

/** Outer package, decided by duck size. */
public enum PackageType {
    WOOD("Wood"), CARDBOARD("Cardboard"), PLASTIC("Plastic");

    private final String label;

    PackageType(String label) {
        this.label = label;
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
