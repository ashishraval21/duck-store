package com.digitalharbor.duckstore.store.domain;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/**
 * Destination categories and their surcharge on the base cost. Common spellings and ISO codes are
 * accepted so that, for example, "United States" is not silently charged the rate for other countries.
 */
public enum Destination {
    USA("0.18", Set.of("USA", "US", "UNITED STATES", "UNITED STATES OF AMERICA")),
    BOLIVIA("0.13", Set.of("BOLIVIA", "BO", "BOL")),
    INDIA("0.19", Set.of("INDIA", "IN", "IND")),
    OTHER("0.15", Set.of());

    private final BigDecimal surchargeRate;
    private final Set<String> names;

    Destination(String surchargeRate, Set<String> names) {
        this.surchargeRate = new BigDecimal(surchargeRate);
        this.names = names;
    }

    /**
     * @param country free-text country name or code
     * @return the matching category, or {@link #OTHER}
     */
    public static Destination fromCountry(String country) {
        // Locale.ROOT: with a Turkish default locale "india" would upper-case to a dotted İ.
        String normalized = country.replace(".", "").strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(d -> d.names.contains(normalized))
                .findFirst()
                .orElse(OTHER);
    }

    /**
     * @return surcharge as a fraction, for example 0.18
     */
    public BigDecimal surchargeRate() {
        return surchargeRate;
    }
}
