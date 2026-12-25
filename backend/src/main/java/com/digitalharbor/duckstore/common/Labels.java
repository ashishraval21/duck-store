package com.digitalharbor.duckstore.common;

import java.util.Arrays;

/** Reads the enums whose JSON form is a label, such as {@code XLarge}. */
public final class Labels {

    private Labels() {
    }

    /**
     * @param constants enum constants whose {@code toString} is their label
     * @param label     text to read, in any case
     * @param what      name used in the failure message
     * @param <E>       enum type
     * @return the constant with that label
     * @throws IllegalArgumentException if there is none
     */
    public static <E extends Enum<E>> E parse(E[] constants, String label, String what) {
        return Arrays.stream(constants)
                .filter(constant -> constant.toString().equalsIgnoreCase(label))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown " + what));
    }
}
