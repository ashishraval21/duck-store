package com.digitalharbor.duckstore.store.packaging;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.warehouse.api.Size;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Chooses the package for a duck size (exercise §3b, rules 1-3). A fixed table, not behaviour. */
@Component
public class PackagingPolicy {

    private static final Map<Size, PackageType> BY_SIZE = new EnumMap<>(Map.of(
            Size.XLARGE, PackageType.WOOD,
            Size.LARGE, PackageType.WOOD,
            Size.MEDIUM, PackageType.CARDBOARD,
            Size.SMALL, PackageType.PLASTIC,
            Size.XSMALL, PackageType.PLASTIC));

    /**
     * @param size duck size
     * @return the package it ships in
     */
    public PackageType packageFor(Size size) {
        return BY_SIZE.get(size);
    }
}
