package com.digitalharbor.duckstore.store.domain;

import com.fasterxml.jackson.annotation.JsonValue;

/** Filling placed inside a package. */
public enum ProtectionType {
    POLYSTYRENE_BALLS("PolystyreneBalls"), BUBBLE_WRAP_BAGS("BubbleWrapBags"),
    MOISTURE_ABSORBING_BEADS("MoistureAbsorbingBeads");

    private final String label;

    ProtectionType(String label) {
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
