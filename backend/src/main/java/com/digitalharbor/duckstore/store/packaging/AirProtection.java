package com.digitalharbor.duckstore.store.packaging;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/** Air freight: bubble wrap for plastic packages, polystyrene balls for wood and cardboard. */
@Component
class AirProtection implements ProtectionStrategy {

    @Override
    public ShippingMode mode() {
        return ShippingMode.AIR;
    }

    @Override
    public List<ProtectionType> protectionFor(PackageType packageType) {
        return List.of(packageType == PackageType.PLASTIC
                ? ProtectionType.BUBBLE_WRAP_BAGS
                : ProtectionType.POLYSTYRENE_BALLS);
    }
}
