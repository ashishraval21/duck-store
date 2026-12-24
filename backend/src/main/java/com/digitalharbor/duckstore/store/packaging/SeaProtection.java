package com.digitalharbor.duckstore.store.packaging;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/** Sea freight: moisture protection and cushioning whatever the package. */
@Component
class SeaProtection implements ProtectionStrategy {

    @Override
    public ShippingMode mode() {
        return ShippingMode.SEA;
    }

    @Override
    public List<ProtectionType> protectionFor(PackageType packageType) {
        return List.of(ProtectionType.MOISTURE_ABSORBING_BEADS, ProtectionType.BUBBLE_WRAP_BAGS);
    }
}
