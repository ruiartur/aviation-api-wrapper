package com.sporty.aviation.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IcaoCodeTest {

    @Test
    void shouldNormalizeLowercaseAndWhitespaceToUppercaseIcao() {
        IcaoCode code = IcaoCode.of(" kjfk ");

        assertThat(code.value()).isEqualTo("KJFK");
        assertThat(code.toString()).isEqualTo("KJFK");
    }

    @ParameterizedTest
    @ValueSource(strings = {"KJFK", "SBGR", "EGLL", "lfpg"})
    void shouldAcceptValidFourLetterIcaoCodes(String raw) {
        IcaoCode code = IcaoCode.of(raw);

        assertThat(code.value()).isEqualTo(raw.toUpperCase());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "JFK", "KJFKX", "1234", "K1FK", "KJ-K", "KJ FK"})
    void shouldRejectInvalidIcaoCodes(String invalid) {
        assertThatThrownBy(() -> IcaoCode.of(invalid))
                .isInstanceOf(InvalidIcaoCodeException.class);
    }
}
