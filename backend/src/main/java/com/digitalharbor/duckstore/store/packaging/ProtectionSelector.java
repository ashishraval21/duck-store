package com.digitalharbor.duckstore.store.packaging;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import com.digitalharbor.duckstore.store.domain.ShippingModeRegistry;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Picks the {@link ProtectionStrategy} registered for a shipping mode. */
@Component
public class ProtectionSelector {

    private final Map<ShippingMode, ProtectionStrategy> strategies;

    /**
     * @param strategies every available strategy, exactly one per mode
     */
    public ProtectionSelector(List<ProtectionStrategy> strategies) {
        this.strategies = ShippingModeRegistry.index(strategies, ProtectionStrategy::mode);
    }

    /**
     * @param mode        shipping mode
     * @param packageType outer package
     * @return the fillings to add
     */
    public List<ProtectionType> select(ShippingMode mode, PackageType packageType) {
        return strategies.get(mode).protectionFor(packageType);
    }
}
