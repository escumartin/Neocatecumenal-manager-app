package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventTitleTest {

    @Test
    void keepsAValidTitleWithoutSurroundingWhitespace() {
        assertThat(new EventTitle("  Palabra ").value()).isEqualTo("Palabra");
    }

    @Test
    void acceptsTheMaximumLengthCountedInCodePoints() {
        assertThat(new EventTitle("😀".repeat(EventTitle.MAX_LENGTH)).value()
                .codePointCount(0, 2 * EventTitle.MAX_LENGTH)).isEqualTo(EventTitle.MAX_LENGTH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Pala\u0000bra", "Pala\nbra", "Pala‮bra", "Pala​bra", "Pala⁦bra",
            "Pala\ud800bra", "Pala\udc00bra", "Palabra\ud83d"})
    void rejectsControlFormatAndLoneSurrogateCharacters(String value) {
        assertThatThrownBy(() -> new EventTitle(value)).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo("title");
            assertThat(failure.code()).isEqualTo("INVALID_FORMAT");
        });
    }
}
