package com.digitalharbor.duckstore.store.packaging;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/** Road freight: polystyrene balls whatever the package. */
@Component
class LandProtection implements ProtectionStrategy {

    @Override
    public ShippingMode mode() {
        return ShippingMode.LAND;
    }

    @Override
    public List<ProtectionType> protectionFor(PackageType packageType) {
        return List.of(ProtectionType.POLYSTYRENE_BALLS);
    }
}
