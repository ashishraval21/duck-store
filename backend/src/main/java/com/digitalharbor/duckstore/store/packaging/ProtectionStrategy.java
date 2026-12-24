package com.digitalharbor.duckstore.store.packaging;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import java.util.List;

/** How a package is filled for one shipping mode (exercise §3b, rules 4-7). */
public interface ProtectionStrategy {

    /**
     * @return the shipping mode this strategy serves
     */
    ShippingMode mode();

    /**
     * @param packageType outer package
     * @return the fillings to add
     */
    List<ProtectionType> protectionFor(PackageType packageType);
}
