package com.digitalharbor.duckstore.store.pricing;

import java.math.BigDecimal;
import java.util.List;

/**
 * Result of pricing an order.
 *
 * @param total amount to pay, scale 2; equals the sum of the line amounts
 * @param lines itemised breakdown, amounts at scale 2
 */
public record Quote(BigDecimal total, List<BreakdownLine> lines) {
}
