package io.github.wesleyosantos91.core.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class CurrencyCodeValidatorTest {

    private final CurrencyCodeValidator validator = new CurrencyCodeValidator();

    @ParameterizedTest
    @ValueSource(strings = {"BRL", "USD", "EUR"})
    void acceptsValidIsoCurrencyCodes(String currencyCode) {
        assertThat(validator.isValid(currencyCode, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"XXX_INVALID", "123", ""})
    void rejectsInvalidCurrencyCodes(String currencyCode) {
        assertThat(validator.isValid(currencyCode, null)).isFalse();
    }

    @Test
    void treatsNullAsValidSoNotBlankHandlesRequiredness() {
        assertThat(validator.isValid(null, null)).isTrue();
    }
}
