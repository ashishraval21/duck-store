package com.digitalharbor.duckstore.store;

import static com.digitalharbor.duckstore.store.domain.Destination.BOLIVIA;
import static com.digitalharbor.duckstore.store.domain.Destination.INDIA;
import static com.digitalharbor.duckstore.store.domain.Destination.USA;
import static com.digitalharbor.duckstore.store.domain.PackageType.PLASTIC;
import static com.digitalharbor.duckstore.store.domain.PackageType.WOOD;
import static com.digitalharbor.duckstore.store.domain.ShippingMode.AIR;
import static com.digitalharbor.duckstore.store.domain.ShippingMode.LAND;
import static com.digitalharbor.duckstore.store.domain.ShippingMode.SEA;
import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.store.domain.Destination;
import com.digitalharbor.duckstore.store.domain.PackageType;
import com.digitalharbor.duckstore.store.domain.ShippingMode;
import com.digitalharbor.duckstore.store.pricing.BreakdownLine;
import com.digitalharbor.duckstore.store.pricing.PricingContext;
import com.digitalharbor.duckstore.store.pricing.PricingEngine;
import com.digitalharbor.duckstore.store.pricing.Quote;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The pricing rules of the exercise, with expected amounts worked out by hand. */
class PricingEngineTest {

    private final PricingEngine engine = TestPricing.engine();

    private Quote quote(String price, int quantity, PackageType pack, Destination to, ShippingMode mode) {
        return engine.price(new PricingContext(new BigDecimal(price), quantity, pack, to, mode));
    }

    private static BigDecimal amount(Quote quote, BreakdownLine.Code code) {
        return quote.lines().stream().filter(l -> l.code() == code).map(BreakdownLine::amount)
                .findFirst().orElse(null);
    }

    @Test
    void percentagesApplyToTheBaseCostAndAreNotCompounded() {
        // base 1010 (101 × 10); -202 quantity; +50.50 wood; +191.90 India; +1010 land
        Quote q = quote("10.00", 101, WOOD, INDIA, LAND);

        assertThat(amount(q, BreakdownLine.Code.BASE_COST)).isEqualByComparingTo("1010.00");
        assertThat(amount(q, BreakdownLine.Code.QUANTITY_DISCOUNT)).isEqualByComparingTo("-202.00");
        assertThat(amount(q, BreakdownLine.Code.PACKAGING)).isEqualByComparingTo("50.50");
        assertThat(amount(q, BreakdownLine.Code.DESTINATION)).isEqualByComparingTo("191.90");
        assertThat(amount(q, BreakdownLine.Code.SHIPPING)).isEqualByComparingTo("1010.00");
        assertThat(q.total()).isEqualByComparingTo("2060.40");
    }

    @ParameterizedTest(name = "quantity {0} discounted: {1}")
    @CsvSource({"99, false", "100, false", "101, true"})
    void quantityDiscountStartsAboveOneHundred(int quantity, boolean discounted) {
        Quote q = quote("1.00", quantity, WOOD, USA, SEA);

        assertThat(amount(q, BreakdownLine.Code.QUANTITY_DISCOUNT) != null).isEqualTo(discounted);
    }

    @Test
    void airDiscountStartsAboveOneThousandUnits() {
        Quote at = quote("1.00", 1000, WOOD, USA, AIR);
        Quote above = quote("1.00", 1001, WOOD, USA, AIR);

        assertThat(amount(at, BreakdownLine.Code.AIR_SHIPPING_DISCOUNT)).isNull();
        assertThat(amount(above, BreakdownLine.Code.SHIPPING)).isEqualByComparingTo("30030.00");
        assertThat(amount(above, BreakdownLine.Code.AIR_SHIPPING_DISCOUNT)).isEqualByComparingTo("-4504.50");
        // 1001 - 200.20 + 50.05 + 180.18 + 30030 - 4504.50
        assertThat(above.total()).isEqualByComparingTo("26556.53");
    }

    @ParameterizedTest(name = "{0} package: {1}")
    @CsvSource({"WOOD, 5.00", "PLASTIC, 10.00", "CARDBOARD, -1.00"})
    void packagingAdjustment(PackageType pack, String expected) {
        assertThat(amount(quote("10.00", 10, pack, USA, SEA), BreakdownLine.Code.PACKAGING))
                .isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({"USA, 18.00", "BOLIVIA, 13.00", "INDIA, 19.00", "OTHER, 15.00"})
    void destinationSurcharge(Destination destination, String expected) {
        assertThat(amount(quote("10.00", 10, WOOD, destination, SEA), BreakdownLine.Code.DESTINATION))
                .isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0} × {1} units: {2}")
    @CsvSource({"LAND, 1, 10", "LAND, 250, 2500", "SEA, 1, 400", "SEA, 5000, 400", "AIR, 1, 30"})
    void shippingCharge(ShippingMode mode, int quantity, String expected) {
        assertThat(amount(quote("10.00", quantity, WOOD, USA, mode), BreakdownLine.Code.SHIPPING))
                .isEqualByComparingTo(expected);
    }

    /** Customers read these texts, so they must state the rates that were applied. */
    @Test
    void descriptionsStateTheRates() {
        assertThat(descriptions(quote("1", 1001, WOOD, INDIA, AIR))).containsExactly("Quantity × unit price",
                "20% discount for more than 100 units", "Wood package +5%", "Destination INDIA +19%",
                "Air shipping, USD 30 per unit", "15% off air shipping for more than 1000 units");
        assertThat(descriptions(quote("1", 1, PLASTIC, USA, LAND)))
                .contains("Plastic package +10%", "Land shipping, USD 10 per unit");
        assertThat(descriptions(quote("1", 1, PackageType.CARDBOARD, USA, SEA)))
                .contains("Cardboard package -1%", "Sea shipping, flat USD 400");
    }

    private static List<String> descriptions(Quote quote) {
        return quote.lines().stream().map(BreakdownLine::description).toList();
    }

    @Test
    void totalIsRoundedOnceHalfUp() {
        // exact 0.50 + 0.025 + 0.090 = 0.615, plus 400 sea freight
        Quote q = quote("0.50", 1, WOOD, USA, SEA);

        assertThat(q.total()).isEqualTo(new BigDecimal("400.62"));
    }

    @Test
    void roundingLineReconcilesTheBreakdownWithTheExactTotal() {
        // exact 10.10 + 0.505 + 1.919 + 10 = 22.524; the rounded lines alone would give 22.53
        Quote q = quote("10.10", 1, WOOD, INDIA, LAND);

        assertThat(q.total()).isEqualTo(new BigDecimal("22.52"));
        assertThat(amount(q, BreakdownLine.Code.ROUNDING)).isEqualByComparingTo("-0.01");
    }

    @Test
    void breakdownAlwaysAddsUpToTheExactlyRoundedTotal() {
        Random random = new Random(42);
        for (int i = 0; i < 5_000; i++) {
            BigDecimal price = BigDecimal.valueOf(1 + random.nextInt(100_000), 2);
            int quantity = 1 + random.nextInt(2_000);
            PackageType pack = PackageType.values()[random.nextInt(3)];
            Destination to = Destination.values()[random.nextInt(4)];
            ShippingMode mode = ShippingMode.values()[random.nextInt(3)];

            Quote q = engine.price(new PricingContext(price, quantity, pack, to, mode));

            BigDecimal sum = q.lines().stream().map(BreakdownLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(q.total()).isEqualByComparingTo(sum);
            assertThat(q.total()).isEqualByComparingTo(independentTotal(price, quantity, pack, to, mode));
        }
    }

    /** The exercise's formula restated in one place, as a second opinion on the engine. */
    private static BigDecimal independentTotal(BigDecimal price, int quantity, PackageType pack,
            Destination to, ShippingMode mode) {
        BigDecimal qty = BigDecimal.valueOf(quantity);
        BigDecimal base = price.multiply(qty);
        String packRate = pack == WOOD ? "0.05" : pack == PLASTIC ? "0.10" : "-0.01";
        String destinationRate = to == USA ? "0.18" : to == BOLIVIA ? "0.13" : to == INDIA ? "0.19" : "0.15";
        BigDecimal factor = BigDecimal.ONE.add(new BigDecimal(packRate)).add(new BigDecimal(destinationRate));
        if (quantity > 100) {
            factor = factor.subtract(new BigDecimal("0.20"));
        }
        BigDecimal freight = switch (mode) {
            case SEA -> new BigDecimal("400");
            case LAND -> qty.multiply(BigDecimal.TEN);
            case AIR -> qty.multiply(new BigDecimal("30"))
                    .multiply(quantity > 1000 ? new BigDecimal("0.85") : BigDecimal.ONE);
        };
        return base.multiply(factor).add(freight).setScale(2, RoundingMode.HALF_UP);
    }
}
