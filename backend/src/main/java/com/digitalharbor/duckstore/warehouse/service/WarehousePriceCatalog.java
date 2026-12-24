package com.digitalharbor.duckstore.warehouse.service;

import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.DuckPriceCatalog;
import com.digitalharbor.duckstore.warehouse.api.Size;
import com.digitalharbor.duckstore.warehouse.repository.DuckRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Warehouse-side implementation of the price lookup offered to other modules. */
@Service
class WarehousePriceCatalog implements DuckPriceCatalog {

    private final DuckRepository ducks;

    WarehousePriceCatalog(DuckRepository ducks) {
        this.ducks = ducks;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BigDecimal> availablePrices(Color color, Size size) {
        return ducks.findAvailablePrices(color, size);
    }
}
