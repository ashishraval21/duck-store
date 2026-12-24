package com.digitalharbor.duckstore.store.controller;

import com.digitalharbor.duckstore.store.dto.OrderPriceRequest;
import com.digitalharbor.duckstore.store.dto.OrderPriceResponse;
import com.digitalharbor.duckstore.store.service.OrderPricingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST interface of the store. */
@RestController
@RequestMapping("/api/v1/store/orders")
@Tag(name = "Store")
public class OrderController {

    private final OrderPricingService pricing;

    OrderController(OrderPricingService pricing) {
        this.pricing = pricing;
    }

    /**
     * @param request order to price
     * @return package, protection, total and breakdown
     */
    @PostMapping("/price")
    @Operation(summary = "Price an order (no stock is reserved)")
    @ApiResponse(responseCode = "200", description = "Priced")
    @ApiResponse(responseCode = "404", description = "PRICE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "AMBIGUOUS_PRICE")
    public OrderPriceResponse price(@Valid @RequestBody OrderPriceRequest request) {
        return pricing.price(request);
    }
}
