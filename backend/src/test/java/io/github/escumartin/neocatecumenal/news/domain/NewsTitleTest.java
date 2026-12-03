package io.github.escumartin.neocatecumenal.news.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NewsTitleTest {

    @Test
    void keepsAValidTitleWithoutSurroundingWhitespace() {
        assertThat(new NewsTitle("  Aviso de la parroquia ").value()).isEqualTo("Aviso de la parroquia");
    }

    @Test
    void normalizesToNfc() {
        assertThat(new NewsTitle("Café").value()).isEqualTo("Café");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", " \t "})
    void rejectsMissingOrBlankTitles(String value) {
        assertInvalid(value, "REQUIRED");
    }

    @Test
    void acceptsTheMaximumLengthCountedInCodePointsAfterStrip() {
        assertThat(new NewsTitle("  " + "😀".repeat(120) + "  ").value().codePointCount(0, 240)).isEqualTo(120);
    }

    @Test
    void rejectsOneCodePointOverTheMaximum() {
        assertInvalid("😀".repeat(121), "TOO_LONG");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Av\u0000iso", "Av\niso", "Av\tiso", "Av‮iso", "Av​iso"})
    void rejectsControlAndFormatCharacters(String value) {
        assertInvalid(value, "INVALID_FORMAT");
    }

    @Test
    void acceptsMarkupVerbatim() {
        assertThat(new NewsTitle("<script>alert(1)</script> **a**").value())
                .isEqualTo("<script>alert(1)</script> **a**");
    }

    private void assertInvalid(String value, String code) {
        assertThatThrownBy(() -> new NewsTitle(value)).isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo("title");
            assertThat(failure.code()).isEqualTo(code);
        });
    }
}
