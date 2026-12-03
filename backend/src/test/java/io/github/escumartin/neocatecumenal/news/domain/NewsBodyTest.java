package io.github.escumartin.neocatecumenal.news.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NewsBodyTest {

    @Test
    void keepsAValidBodyWithoutSurroundingWhitespace() {
        assertThat(new NewsBody("\n  Reunión el jueves \n").value()).isEqualTo("Reunión el jueves");
    }

    @Test
    void normalizesToNfc() {
        assertThat(new NewsBody("Café").value()).isEqualTo("Café");
    }

    @Test
    void convertsWindowsAndOldMacLineBreaksToNewline() {
        assertThat(new NewsBody("uno\r\ndos\rtres\ncuatro").value()).isEqualTo("uno\ndos\ntres\ncuatro");
    }

    @Test
    void keepsTabsAndNewlines() {
        assertThat(new NewsBody("a\tb\nc").value()).isEqualTo("a\tb\nc");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", " \n\t\r\n "})
    void rejectsMissingOrBlankBodies(String value) {
        assertInvalid(value, "REQUIRED");
    }

    @Test
    void acceptsTheMaximumLengthCountedInCodePoints() {
        assertThat(new NewsBody("😀".repeat(4000)).value().codePointCount(0, 8000)).isEqualTo(4000);
    }

    @Test
    void rejectsOneCodePointOverTheMaximum() {
        assertInvalid("😀".repeat(4001), "TOO_LONG");
    }

    @Test
    void countsTheLimitAfterStrip() {
        assertThat(new NewsBody("  " + "a".repeat(4000) + "  ").value()).hasSize(4000);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Av\u0000iso", "Av\u0007iso", "Av\u001Biso", "Av\u007Fiso"})
    void rejectsControlCharactersOtherThanNewlineAndTab(String value) {
        assertInvalid(value, "INVALID_FORMAT");
    }

    @Test
    void acceptsMarkupVerbatim() {
        assertThat(new NewsBody("<script>alert(1)</script>\n[a](http://x) **b**").value())
                .isEqualTo("<script>alert(1)</script>\n[a](http://x) **b**");
    }

    private void assertInvalid(String value, String code) {
        assertThatThrownBy(() -> new NewsBody(value)).isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo("body");
            assertThat(failure.code()).isEqualTo(code);
        });
    }
}
