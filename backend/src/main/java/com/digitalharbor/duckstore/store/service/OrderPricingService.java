package com.digitalharbor.duckstore.store.service;

import com.digitalharbor.duckstore.common.exception.BusinessException;
import com.digitalharbor.duckstore.common.exception.ErrorCode;
import com.digitalharbor.duckstore.store.domain.Destination;
import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.dto.OrderPriceRequest;
import com.digitalharbor.duckstore.store.dto.OrderPriceResponse;
import com.digitalharbor.duckstore.store.packaging.PackagingPolicy;
import com.digitalharbor.duckstore.store.packaging.ProtectionSelector;
import com.digitalharbor.duckstore.store.pricing.PricingContext;
import com.digitalharbor.duckstore.store.pricing.PricingEngine;
import com.digitalharbor.duckstore.store.pricing.Quote;
import com.digitalharbor.duckstore.warehouse.api.DuckPriceCatalog;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Prices an order: resolve the unit price, choose packaging and protection, run the pricing
 * engine. It reads inventory only through {@link DuckPriceCatalog} and changes nothing: no stock
 * is reserved.
 */
@Service
public class OrderPricingService {

    private final DuckPriceCatalog catalog;
    private final PackagingPolicy packaging;
    private final ProtectionSelector protection;
    private final PricingEngine engine;

    /**
     * @param catalog    warehouse price lookup
     * @param packaging  package rules
     * @param protection protection rules
     * @param engine     price calculation
     */
    public OrderPricingService(DuckPriceCatalog catalog, PackagingPolicy packaging, ProtectionSelector protection,
            PricingEngine engine) {
        this.catalog = catalog;
        this.packaging = packaging;
        this.protection = protection;
        this.engine = engine;
    }

    /**
     * @param request validated order
     * @return package, protection, total and breakdown
     * @throws BusinessException {@code PRICE_NOT_FOUND} if the duck is not in stock, or
     *                           {@code AMBIGUOUS_PRICE} if it is in stock at several prices
     */
    public OrderPriceResponse price(OrderPriceRequest request) {
        BigDecimal unitPrice = resolveUnitPrice(request);
        PackageType packageType = packaging.packageFor(request.size());
        Destination destination = Destination.fromCountry(request.destinationCountry());
        Quote quote = engine.price(new PricingContext(unitPrice, request.quantity(), packageType,
                destination, request.shippingMode()));
        return new OrderPriceResponse(packageType, protection.select(request.shippingMode(), packageType),
                quote.total(), "USD", unitPrice.setScale(2), destination, quote.lines());
    }

    /** Never picks one of several prices: any automatic choice would silently mis-charge someone. */
    private BigDecimal resolveUnitPrice(OrderPriceRequest request) {
        List<BigDecimal> prices = catalog.availablePrices(request.color(), request.size());
        String duck = request.color() + " " + request.size() + " duck";
        if (prices.isEmpty()) {
            throw new BusinessException(ErrorCode.PRICE_NOT_FOUND, "No " + duck + " is in stock");
        }
        if (prices.size() > 1) {
            throw new BusinessException(ErrorCode.AMBIGUOUS_PRICE,
                    "The " + duck + " is in stock at several prices; the warehouse must settle on one",
                    Map.of("candidatePrices", prices));
        }
        return prices.get(0);
    }
}
