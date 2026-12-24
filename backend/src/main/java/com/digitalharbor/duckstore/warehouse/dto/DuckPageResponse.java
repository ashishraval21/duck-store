package com.digitalharbor.duckstore.warehouse.dto;

import java.util.List;

/**
 * One page of the duck listing.
 *
 * @param content       ducks on this page
 * @param page          zero-based page index
 * @param size          requested page size
 * @param totalElements number of active ducks
 * @param totalPages    number of pages
 */
public record DuckPageResponse(List<DuckResponse> content, int page, int size, long totalElements,
        int totalPages) {
}
