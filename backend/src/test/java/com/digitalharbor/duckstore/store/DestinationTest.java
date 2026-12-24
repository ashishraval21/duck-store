package com.digitalharbor.duckstore.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.store.domain.Destination;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Country text to rate category, including spellings that must not fall into "other". */
class DestinationTest {

    @ParameterizedTest(name = "\"{0}\" -> {1}")
    @CsvSource({
            "USA, USA", "usa, USA", "U.S.A., USA", "us, USA", "'  United   States ', USA",
            "United States of America, USA", "Bolivia, BOLIVIA", "BO, BOLIVIA", "India, INDIA",
            "in, INDIA", "Canada, OTHER", "Indiana, OTHER", "United Kingdom, OTHER"
    })
    void classifies(String country, Destination expected) {
        assertThat(Destination.fromCountry(country)).isEqualTo(expected);
    }

    @Test
    void doesNotDependOnTheServerLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(Destination.fromCountry("india")).isEqualTo(Destination.INDIA);
        } finally {
            Locale.setDefault(original);
        }
    }
}
