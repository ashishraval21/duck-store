package com.digitalharbor.duckstore.warehouse;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.Size;
import com.digitalharbor.duckstore.warehouse.dto.AddDuckRequest;
import com.digitalharbor.duckstore.warehouse.dto.UpdateDuckRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Field limits of the warehouse requests. */
class RequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @ParameterizedTest(name = "add price={0} quantity={1} valid={2}")
    @CsvSource({
            "0.01, 1, true", "9999999999.99, 1000000000, true",
            "0, 1, false", "-1, 1, false", "10.001, 1, false", "10000000000, 1, false",
            "10, 0, false", "10, -5, false", "10, 1000000001, false"
    })
    void addLimits(BigDecimal price, int quantity, boolean valid) {
        var request = new AddDuckRequest(Color.RED, Size.LARGE, price, quantity);

        assertThat(validator.validate(request).isEmpty()).isEqualTo(valid);
    }

    @Test
    void anEditMaySetStockToZeroButNotBelow() {
        assertThat(validator.validate(new UpdateDuckRequest(BigDecimal.ONE, 0, 0L))).isEmpty();
        assertThat(validator.validate(new UpdateDuckRequest(BigDecimal.ONE, -1, 0L))).hasSize(1);
    }

    /** Adds may accumulate more than one add can bring; such a duck must stay editable. */
    @Test
    void anEditAcceptsAnyStockThatAddsCanAccumulate() {
        assertThat(validator.validate(new UpdateDuckRequest(BigDecimal.ONE, Integer.MAX_VALUE, 0L))).isEmpty();
    }

    @Test
    void everyFieldIsRequired() {
        assertThat(validator.validate(new AddDuckRequest(null, null, null, null))).hasSize(4);
        assertThat(validator.validate(new UpdateDuckRequest(null, null, null))).hasSize(3);
    }
}
