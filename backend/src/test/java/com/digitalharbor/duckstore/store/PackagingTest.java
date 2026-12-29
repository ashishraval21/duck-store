package com.digitalharbor.duckstore.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ProtectionType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import com.digitalharbor.duckstore.store.domain.ShippingModeRegistry;
import com.digitalharbor.duckstore.store.packaging.PackagingPolicy;
import com.digitalharbor.duckstore.store.packaging.ProtectionSelector;
import com.digitalharbor.duckstore.warehouse.api.Size;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Packaging (§3b rules 1-3) and the complete protection matrix (rules 4-7). */
class PackagingTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"XLARGE, WOOD", "LARGE, WOOD", "MEDIUM, CARDBOARD", "SMALL, PLASTIC", "XSMALL, PLASTIC"})
    void packageDependsOnSize(Size size, PackageType expected) {
        assertThat(new PackagingPolicy().packageFor(size)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({
            "AIR,  WOOD,      POLYSTYRENE_BALLS",
            "AIR,  CARDBOARD, POLYSTYRENE_BALLS",
            "AIR,  PLASTIC,   BUBBLE_WRAP_BAGS",
            "LAND, WOOD,      POLYSTYRENE_BALLS",
            "LAND, CARDBOARD, POLYSTYRENE_BALLS",
            "LAND, PLASTIC,   POLYSTYRENE_BALLS",
            "SEA,  WOOD,      MOISTURE_ABSORBING_BEADS+BUBBLE_WRAP_BAGS",
            "SEA,  CARDBOARD, MOISTURE_ABSORBING_BEADS+BUBBLE_WRAP_BAGS",
            "SEA,  PLASTIC,   MOISTURE_ABSORBING_BEADS+BUBBLE_WRAP_BAGS"
    })
    void protectionDependsOnShippingModeAndPackage(ShippingMode mode, PackageType pack, String expected) {
        assertThat(TestPricing.protection().select(mode, pack)).containsExactly(
                Arrays.stream(expected.split("\\+")).map(ProtectionType::valueOf)
                        .toArray(ProtectionType[]::new));
    }

    @Test
    void aShippingModeWithoutAStrategyStopsStartUp() {
        assertThatIllegalStateException().isThrownBy(() -> new ProtectionSelector(List.of()))
                .withMessageContaining("Missing strategy");
    }

    @Test
    void twoStrategiesForOneShippingModeStopStartUp() {
        List<ShippingMode> twiceLand =
                List.of(ShippingMode.LAND, ShippingMode.AIR, ShippingMode.SEA, ShippingMode.LAND);

        assertThatIllegalStateException().isThrownBy(() -> ShippingModeRegistry.index(twiceLand, mode -> mode))
                .withMessageContaining("Two strategies for shipping mode Land");
    }
}
