package com.digitalharbor.duckstore.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The pricing endpoint end to end: warehouse data in, JSON quote out. */
class OrderPricingApiIT extends IntegrationTest {

    private Reply price(String color, String size, int quantity, String country, String mode) {
        return send("POST", "/api/v1/store/orders/price",
                ("{\"color\":\"%s\",\"size\":\"%s\",\"quantity\":%d,"
                        + "\"destinationCountry\":\"%s\",\"shippingMode\":\"%s\"}")
                        .formatted(color, size, quantity, country, mode));
    }

    @Test
    void quotesFromTheWarehousePriceWithAnItemisedBreakdown() {
        add("Red", "XLarge", "10.00", 500);

        Reply reply = price("Red", "XLarge", 101, "India", "Air");

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.body().get("packageType").asText()).isEqualTo("Wood");
        assertThat(reply.body().get("protectionTypes").get(0).asText()).isEqualTo("PolystyreneBalls");
        // 1010 - 202 + 50.50 + 191.90 + 3030
        assertThat(reply.body().get("total").decimalValue()).isEqualByComparingTo("4080.40");
        assertThat(reply.body().get("breakdown").findValuesAsText("code")).containsExactly(
                "BASE_COST", "QUANTITY_DISCOUNT", "PACKAGING", "DESTINATION", "SHIPPING");
    }

    @Test
    void seaShipmentsListBothProtections() {
        add("Black", "Small", "3", 1);

        Reply reply = price("Black", "Small", 1, "Chile", "Sea");

        assertThat(reply.body().get("protectionTypes")).extracting(node -> node.asText())
                .containsExactly("MoistureAbsorbingBeads", "BubbleWrapBags");
        assertThat(reply.body().get("destinationCategory").asText()).isEqualTo("OTHER");
    }

    @Test
    void deletedAndSoldOutDucksDoNotCountAsPrices() {
        long deleted = add("Red", "Large", "99", 5).body().get("id").asLong();
        send("DELETE", "/api/v1/ducks/" + deleted + "?version=0", null);
        long soldOut = add("Red", "Large", "50", 5).body().get("id").asLong();
        send("PUT", "/api/v1/ducks/" + soldOut, updateJson("50", 0, 0));

        assertThat(price("Red", "Large", 1, "USA", "Land").status()).isEqualTo(404);

        add("Red", "Large", "10", 5);
        assertThat(price("Red", "Large", 1, "USA", "Land").body().get("unitPrice").decimalValue())
                .isEqualByComparingTo("10");
    }

    @Test
    void severalActivePricesAreAConflictThatNamesThem() {
        add("Green", "Medium", "12", 1);
        add("Green", "Medium", "10", 1);

        Reply reply = price("Green", "Medium", 1, "USA", "Land");

        assertThat(reply.status()).isEqualTo(409);
        assertThat(reply.body().get("code").asText()).isEqualTo("AMBIGUOUS_PRICE");
        assertThat(reply.body().get("candidatePrices")).extracting(node -> node.decimalValue().intValueExact())
                .containsExactly(10, 12);
    }

    @Test
    void anOrderLargerThanStockIsStillQuotedAndStockIsUntouched() {
        add("Red", "Large", "10", 1);

        assertThat(price("Red", "Large", 1000, "USA", "Land").status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT quantity FROM duck", Integer.class)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":0,"
                    + "\"destinationCountry\":\"USA\",\"shippingMode\":\"Air\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":-1,"
                    + "\"destinationCountry\":\"USA\",\"shippingMode\":\"Air\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":1,"
                    + "\"destinationCountry\":\"  \",\"shippingMode\":\"Air\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":1,"
                    + "\"destinationCountry\":\"USA\",\"shippingMode\":\"Rail\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":1,"
                    + "\"destinationCountry\":\"USA\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":1,"
                    + "\"destinationCountry\":\"USA\",\"shippingMode\":\"Air\",\"price\":1}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":1,"
                    + "\"destinationCountry\":91,\"shippingMode\":\"Air\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"quantity\":\"1\","
                    + "\"destinationCountry\":\"USA\",\"shippingMode\":\"Air\"}"
    })
    void invalidOrdersAreRejected(String body) {
        assertThat(send("POST", "/api/v1/store/orders/price", body).status()).isEqualTo(400);
    }

    /** Every size with every shipping mode: package, protection and total, as the exercise lists them. */
    @ParameterizedTest
    @CsvSource({
            // size, mode, package, protections, total for 10 units at 10 to the USA
            "XLarge, Land, Wood,      PolystyreneBalls,                    223.00",
            "XLarge, Air,  Wood,      PolystyreneBalls,                    423.00",
            "XLarge, Sea,  Wood,      MoistureAbsorbingBeads+BubbleWrapBags, 523.00",
            "Large,  Land, Wood,      PolystyreneBalls,                    223.00",
            "Large,  Air,  Wood,      PolystyreneBalls,                    423.00",
            "Large,  Sea,  Wood,      MoistureAbsorbingBeads+BubbleWrapBags, 523.00",
            "Medium, Land, Cardboard, PolystyreneBalls,                    217.00",
            "Medium, Air,  Cardboard, PolystyreneBalls,                    417.00",
            "Medium, Sea,  Cardboard, MoistureAbsorbingBeads+BubbleWrapBags, 517.00",
            "Small,  Land, Plastic,   PolystyreneBalls,                    228.00",
            "Small,  Air,  Plastic,   BubbleWrapBags,                      428.00",
            "Small,  Sea,  Plastic,   MoistureAbsorbingBeads+BubbleWrapBags, 528.00",
            "XSmall, Land, Plastic,   PolystyreneBalls,                    228.00",
            "XSmall, Air,  Plastic,   BubbleWrapBags,                      428.00",
            "XSmall, Sea,  Plastic,   MoistureAbsorbingBeads+BubbleWrapBags, 528.00"
    })
    void everySizeAndShippingModeThroughTheApi(String size, String mode, String pack, String protections,
            String total) {
        add("Red", size, "10", 1);

        Reply reply = price("Red", size, 10, "USA", mode);

        assertThat(reply.body().get("packageType").asText()).isEqualTo(pack);
        assertThat(reply.body().get("protectionTypes")).extracting(node -> node.asText())
                .containsExactly(protections.split("\\+"));
        assertThat(reply.body().get("total").decimalValue()).isEqualByComparingTo(total);
    }

    /** Both thresholds end to end: 100/101 for the discount, 1000/1001 for the air charge. */
    @ParameterizedTest
    @CsvSource({"100, 4230.00", "101, 4070.30", "1000, 40300.00", "1001, 35835.80"})
    void quantityThresholdsThroughTheApi(int quantity, String total) {
        add("Red", "Large", "10", 1);

        Reply reply = price("Red", "Large", quantity, "USA", "Air");

        assertThat(reply.body().get("total").decimalValue()).isEqualByComparingTo(total);
    }

    @Test
    void wrongMethodAndUnknownPathKeepTheirStatusAndCarryACode() {
        Reply wrongMethod = send("GET", "/api/v1/store/orders/price", null);

        assertThat(wrongMethod.status()).isEqualTo(405);
        assertThat(wrongMethod.body().get("code").asText()).isEqualTo("METHOD_NOT_ALLOWED");
        assertThat(send("GET", "/api/v1/nothing", null).status()).isEqualTo(404);
    }
}
