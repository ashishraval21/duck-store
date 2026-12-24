package com.digitalharbor.duckstore.store.dto;

import com.digitalharbor.duckstore.store.domain.Destination;
import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.pricing.BreakdownLine;
import java.math.BigDecimal;
import java.util.List;

/**
 * A priced order.
 *
 * @param packageType         outer package
 * @param protectionTypes     fillings
 * @param total               amount to pay
 * @param currency            always USD
 * @param unitPrice           warehouse price that was applied
 * @param destinationCategory rate group the country fell into
 * @param breakdown           lines whose amounts add up to the total
 */
public record OrderPriceResponse(
        PackageType packageType,
        List<ProtectionType> protectionTypes,
        BigDecimal total,
        String currency,
        BigDecimal unitPrice,
        Destination destinationCategory,
        List<BreakdownLine> breakdown) {
}
