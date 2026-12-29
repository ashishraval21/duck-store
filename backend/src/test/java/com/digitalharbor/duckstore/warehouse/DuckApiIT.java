package com.digitalharbor.duckstore.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.digitalharbor.duckstore.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Warehouse endpoints over HTTP against PostgreSQL. */
class DuckApiIT extends IntegrationTest {

    @Test
    void addingTheSameDuckMergesQuantitiesAndDifferentPricesStaySeparate() {
        Reply first = add("Red", "XLarge", "200", 5);
        Reply second = add("red", "xlarge", "200.00", 7);
        Reply otherPrice = add("Red", "XLarge", "200.01", 1);

        assertThat(first.status()).isEqualTo(201);
        assertThat(second.status()).isEqualTo(200);
        assertThat(second.body().get("id")).isEqualTo(first.body().get("id"));
        assertThat(second.body().get("quantity").asInt()).isEqualTo(12);
        assertThat(otherPrice.status()).isEqualTo(201);
    }

    @Test
    void listingIsSortedByQuantityAndPaged() {
        add("Red", "Large", "10", 30);
        add("Green", "Large", "10", 10);
        add("Black", "Large", "10", 20);

        Reply ascending = send("GET", "/api/v1/ducks?size=2", null);
        Reply descending = send("GET", "/api/v1/ducks?direction=desc", null);

        assertThat(ascending.body().get("content").findValuesAsText("quantity")).containsExactly("10", "20");
        assertThat(ascending.body().get("totalElements").asInt()).isEqualTo(3);
        assertThat(ascending.body().get("totalPages").asInt()).isEqualTo(2);
        assertThat(descending.body().get("content").findValuesAsText("quantity")).containsExactly("30", "20", "10");
    }

    /** Without a tie-breaker, ducks of equal quantity could repeat on one page and be missing from the next. */
    @Test
    void ducksOfEqualQuantityAreListedInIdOrderInBothDirections() {
        List<String> ids = new ArrayList<>();
        for (String color : List.of("Red", "Green", "Yellow", "Black")) {
            ids.add(add(color, "Large", "10", 5).body().get("id").asText());
        }
        // moves the first row behind the others in the table
        send("PUT", "/api/v1/ducks/" + ids.get(0), updateJson("11", 5, 0));

        for (String direction : List.of("asc", "desc")) {
            List<String> listed = new ArrayList<>();
            for (int page = 0; page < 2; page++) {
                listed.addAll(send("GET", "/api/v1/ducks?size=2&direction=" + direction + "&page=" + page, null)
                        .body().get("content").findValuesAsText("id"));
            }
            assertThat(listed).isEqualTo(ids);
        }
    }

    @Test
    void editChangesPriceAndQuantityOnly() {
        Reply added = add("Red", "Large", "10", 5);
        String path = "/api/v1/ducks/" + added.body().get("id").asLong();

        Reply updated = send("PUT", path, updateJson("12.50", 0, 0));
        Reply withColor = send("PUT", path, "{\"color\":\"Black\",\"price\":1,\"quantity\":1,\"version\":1}");

        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.body().get("price").decimalValue()).isEqualByComparingTo("12.50");
        assertThat(updated.body().get("quantity").asInt()).isZero();
        assertThat(updated.body().get("color").asText()).isEqualTo("Red");
        assertThat(withColor.status()).isEqualTo(400);
        assertThat(withColor.body().get("errors").get(0).get("field").asText()).isEqualTo("color");
    }

    @Test
    void editBasedOnAnOldVersionIsRejected() {
        Reply added = add("Red", "Large", "10", 5);
        String path = "/api/v1/ducks/" + added.body().get("id").asLong();
        add("Red", "Large", "10", 100); // stock arrives after the form was opened

        Reply stale = send("PUT", path, updateJson("10", 5, 0));

        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.body().get("code").asText()).isEqualTo("STALE_VERSION");
        assertThat(jdbc.queryForObject("SELECT quantity FROM duck", Integer.class)).isEqualTo(105);
    }

    @Test
    void editCannotCreateASecondDuckWithTheSameIdentity() {
        add("Red", "Large", "10", 5);
        Reply other = add("Red", "Large", "11", 5);

        Reply clash = send("PUT", "/api/v1/ducks/" + other.body().get("id").asLong(), updateJson("10", 5, 0));

        assertThat(clash.status()).isEqualTo(409);
        assertThat(clash.body().get("code").asText()).isEqualTo("DUPLICATE_DUCK");
    }

    @Test
    void deleteIsLogicalAndTheDuckCanBeAddedAgain() {
        long id = add("Red", "Large", "10", 5).body().get("id").asLong();

        assertThat(send("DELETE", "/api/v1/ducks/" + id + "?version=0", null).status()).isEqualTo(204);
        assertThat(send("DELETE", "/api/v1/ducks/" + id + "?version=0", null).status()).isEqualTo(404);
        assertThat(send("PUT", "/api/v1/ducks/" + id, updateJson("1", 1, 1)).status()).isEqualTo(404);
        assertThat(send("GET", "/api/v1/ducks", null).body().get("totalElements").asInt()).isZero();
        assertThat(jdbc.queryForObject("SELECT deleted FROM duck WHERE id = ?", Boolean.class, id)).isTrue();

        Reply again = add("Red", "Large", "10", 2);

        assertThat(again.status()).isEqualTo(201);
        assertThat(again.body().get("id").asLong()).isNotEqualTo(id);
        assertThat(again.body().get("quantity").asInt()).isEqualTo(2);
    }

    @Test
    void stockThatWouldOverflowIsRefusedAndNothingChanges() {
        for (int i = 0; i < 2; i++) {
            add("Red", "Large", "10", 1_000_000_000);
        }

        Reply overflow = add("Red", "Large", "10", 1_000_000_000);

        assertThat(overflow.status()).isEqualTo(409);
        assertThat(overflow.body().get("code").asText()).isEqualTo("QUANTITY_LIMIT_EXCEEDED");
        assertThat(jdbc.queryForObject("SELECT quantity FROM duck", Integer.class)).isEqualTo(2_000_000_000);
    }

    @Test
    void thePriceOfADuckWithVeryLargeStockCanBeEdited() {
        add("Red", "Large", "10", 1_000_000_000);
        Reply merged = add("Red", "Large", "10", 1_000_000_000);

        Reply edited = send("PUT", "/api/v1/ducks/" + merged.body().get("id").asLong(),
                updateJson("11", 2_000_000_000, 1));

        assertThat(edited.status()).isEqualTo(200);
        assertThat(edited.body().get("quantity").asInt()).isEqualTo(2_000_000_000);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"color\":\"Blue\",\"size\":\"Large\",\"price\":1,\"quantity\":1}",
            "{\"color\":0,\"size\":\"Large\",\"price\":1,\"quantity\":1}",
            "{\"color\":\"Red\",\"size\":\"Huge\",\"price\":1,\"quantity\":1}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"quantity\":1.5}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":\"abc\",\"quantity\":1}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1.005,\"quantity\":1}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"quantity\":3000000000}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"quantity\":1,\"deleted\":true}",
            "{}", "not json", "",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":\"3.00\",\"quantity\":1}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"quantity\":\"2\"}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"quantity\":1} extra",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":3.001,\"quantity\":1}"
    })
    void invalidAddsAreRejectedWithAProblemDocument(String body) {
        Reply reply = send("POST", "/api/v1/ducks", body);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("code").asText()).isIn("VALIDATION_FAILED", "MALFORMED_REQUEST");
        assertThat(reply.body().toString()).doesNotContain("com.digitalharbor", "Exception");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM duck", Integer.class)).isZero();
    }

    /** A repeated key is ambiguous, wherever it sits in the body: before or after the last required field. */
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"quantity\":1,\"quantity\":50}",
            "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,\"price\":2,\"quantity\":1}"
    })
    void aRepeatedJsonKeyIsRejectedAndStoresNothing(String body) {
        Reply reply = send("POST", "/api/v1/ducks", body);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("code").asText()).isEqualTo("MALFORMED_REQUEST");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM duck", Integer.class)).isZero();
    }

    /** Exponents near the int limit overflow a digit count, so the price also needs a maximum. */
    @ParameterizedTest
    @ValueSource(strings = {"10000000000", "100e2147483646", "123456e2147483646", "1e2147483647"})
    void aPriceAboveTheMaximumIsRejectedAndNothingChanges(String price) {
        long id = add("Red", "Large", "10", 1).body().get("id").asLong();

        Reply added = add("Red", "Large", price, 1);
        Reply keyed = addWithKey("huge", duckJson("Red", "Large", price, 1));
        Reply edited = send("PUT", "/api/v1/ducks/" + id, updateJson(price, 1, 0));

        assertThat(List.of(added, keyed, edited)).allSatisfy(reply -> {
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.body().get("code").asText()).isEqualTo("VALIDATION_FAILED");
        });
        assertThat(jdbc.queryForList("SELECT price::text || ' x ' || quantity FROM duck", String.class))
                .containsExactly("10.00 x 1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101", "direction=sideways", "page=abc"})
    void invalidListParametersAreRejected(String query) {
        assertThat(send("GET", "/api/v1/ducks?" + query, null).status()).isEqualTo(400);
    }

    @Test
    void deleteBasedOnAnOldVersionKeepsStockTheCallerNeverSaw() {
        long id = add("Red", "Large", "10", 42).body().get("id").asLong();
        add("Red", "Large", "10", 1000);

        Reply stale = send("DELETE", "/api/v1/ducks/" + id + "?version=0", null);

        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.body().get("code").asText()).isEqualTo("STALE_VERSION");
        assertThat(jdbc.queryForObject("SELECT quantity FROM duck WHERE NOT deleted", Integer.class))
                .isEqualTo(1042);
    }

    @Test
    void deleteWithoutAVersionIsRejected() {
        long id = add("Red", "Large", "10", 1).body().get("id").asLong();

        assertThat(send("DELETE", "/api/v1/ducks/" + id, null).status()).isEqualTo(400);
    }

    @Test
    void trailingZerosDoNotMakeAPriceTooPrecise() {
        Reply first = add("Red", "Large", "3.000", 1);
        Reply second = add("Red", "Large", "3", 1);

        assertThat(first.status()).isEqualTo(201);
        assertThat(second.status()).isEqualTo(200);
        assertThat(second.body().get("price").decimalValue()).isEqualByComparingTo("3");
    }

    /** The UI attaches each message to its input by this name. */
    @Test
    void validationErrorsNameTheOffendingFields() {
        Reply reply = send("POST", "/api/v1/ducks",
                "{\"color\":\"Red\",\"size\":\"Large\",\"price\":-1,\"quantity\":0}");

        assertThat(reply.body().get("errors").findValuesAsText("field")).containsExactlyInAnyOrder("price", "quantity");
    }

    @Test
    void everyOperationDocumentsItsErrorsAsProblemDocuments() {
        JsonNode paths = send("GET", "/v3/api-docs", null).body().get("paths");

        paths.forEach(path -> path.forEach(operation -> {
            JsonNode responses = operation.get("responses");
            assertThat(responses.fieldNames()).toIterable().contains("400", "500", "503");
            assertThat(responses.has("415")).isEqualTo(operation.has("requestBody"));
            assertThat(responses.has("413")).isEqualTo(operation.has("requestBody"));
            responses.fields().forEachRemaining(response -> {
                if (response.getKey().charAt(0) >= '4') {
                    assertThat(response.getValue().get("content").fieldNames()).toIterable()
                            .containsExactly("application/problem+json");
                }
            });
        }));
        assertThat(paths.get("/api/v1/ducks").get("post").get("responses").has("409")).isTrue();
    }

    @Test
    void healthAndApiDocumentationAreAvailable() {
        assertThat(send("GET", "/actuator/health/readiness", null).body().get("status").asText()).isEqualTo("UP");
        assertThat(send("GET", "/v3/api-docs", null).body().get("paths").has("/api/v1/store/orders/price")).isTrue();
    }

    @Test
    void theSchemaItselfRejectsInvalidRows() {
        String insert = "INSERT INTO duck (color, size, price, quantity) VALUES (?, ?, ?::numeric, ?)";
        jdbc.update(insert, "RED", "LARGE", "1", 1);

        assertThatThrownBy(() -> jdbc.update(insert, "RED", "LARGE", "1.00", 1))
                .hasMessageContaining("ux_duck_active_identity");
        assertThatThrownBy(() -> jdbc.update(insert, "BLUE", "LARGE", "1", 1))
                .hasMessageContaining("check constraint");
        assertThatThrownBy(() -> jdbc.update(insert, "RED", "SMALL", "0", 1))
                .hasMessageContaining("check constraint");
        assertThatThrownBy(() -> jdbc.update(insert, "RED", "SMALL", "1", -1))
                .hasMessageContaining("check constraint");
    }
}
