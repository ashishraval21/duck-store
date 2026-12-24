package com.digitalharbor.duckstore.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.when;

import com.digitalharbor.duckstore.common.exception.BusinessException;
import com.digitalharbor.duckstore.common.exception.ErrorCode;
import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import com.digitalharbor.duckstore.store.dto.OrderPriceRequest;
import com.digitalharbor.duckstore.store.dto.OrderPriceResponse;
import com.digitalharbor.duckstore.store.packaging.PackagingPolicy;
import com.digitalharbor.duckstore.store.service.OrderPricingService;
import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.DuckPriceCatalog;
import com.digitalharbor.duckstore.warehouse.api.Size;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Price resolution policy, with the warehouse replaced by a mock catalog. */
@ExtendWith(MockitoExtension.class)
class OrderPricingServiceTest {

    @Mock
    private DuckPriceCatalog catalog;

    private OrderPricingService service;

    private final OrderPriceRequest order =
            new OrderPriceRequest(Color.RED, Size.MEDIUM, 2, "Peru", ShippingMode.SEA);

    @BeforeEach
    void setUp() {
        service = new OrderPricingService(catalog, new PackagingPolicy(), TestPricing.protection(),
                TestPricing.engine());
    }

    @Test
    void usesTheSingleAvailablePrice() {
        when(catalog.availablePrices(Color.RED, Size.MEDIUM)).thenReturn(List.of(new BigDecimal("10")));

        OrderPriceResponse response = service.price(order);

        assertThat(response.unitPrice()).isEqualByComparingTo("10.00");
        assertThat(response.packageType()).isEqualTo(PackageType.CARDBOARD);
        // 20 - 0.20 + 3.00 + 400
        assertThat(response.total()).isEqualByComparingTo("422.80");
    }

    @Test
    void refusesToChooseBetweenSeveralPrices() {
        when(catalog.availablePrices(Color.RED, Size.MEDIUM))
                .thenReturn(List.of(new BigDecimal("10.00"), new BigDecimal("12.00")));

        BusinessException thrown = catchThrowableOfType(BusinessException.class, () -> service.price(order));

        assertThat(thrown.code()).isEqualTo(ErrorCode.AMBIGUOUS_PRICE);
        assertThat(thrown.details()).containsKey("candidatePrices");
    }

    @Test
    void reportsUnavailableDucks() {
        when(catalog.availablePrices(Color.RED, Size.MEDIUM)).thenReturn(List.of());

        BusinessException thrown = catchThrowableOfType(BusinessException.class, () -> service.price(order));

        assertThat(thrown.code()).isEqualTo(ErrorCode.PRICE_NOT_FOUND);
    }
}
