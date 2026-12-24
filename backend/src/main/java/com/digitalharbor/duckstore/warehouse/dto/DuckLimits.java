package com.digitalharbor.duckstore.warehouse.dto;

/** Input limits shared by the request DTOs. */
final class DuckLimits {

    /** Keeps single values well inside the INTEGER column; accumulated overflow is handled separately. */
    static final int MAX_QUANTITY = 1_000_000_000;

    private DuckLimits() {
    }
}
