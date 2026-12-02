package io.github.escumartin.neocatecumenal.spaces.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class VenueNameTest {

    @Test
    void keepsAValidName() {
        assertThat(new VenueName("Sea view").value()).isEqualTo("Sea view");
    }

    @Test
    void trimsSurroundingWhitespace() {
        assertThat(new VenueName("  Sea view \t").value()).isEqualTo("Sea view");
    }

    @Test
    void acceptsASingleCharacter() {
        assertThat(new VenueName("A").value()).isEqualTo("A");
    }

    @Test
    void acceptsEightyCharacters() {
        assertThat(new VenueName("x".repeat(80)).value()).hasSize(80);
    }

    @Test
    void countsTheLengthAfterTrimming() {
        assertThat(new VenueName(" " + "x".repeat(80) + " ").value()).hasSize(80);
    }

    @Test
    void rejectsMoreThanEightyCharacters() {
        assertThatThrownBy(() -> new VenueName("x".repeat(81)))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("name");
                    assertThat(failure.code()).isEqualTo("TOO_LONG");
                });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   \t "})
    void rejectsAMissingOrBlankName(String value) {
        assertThatThrownBy(() -> new VenueName(value))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("name");
                    assertThat(failure.code()).isEqualTo("REQUIRED");
                });
    }

    @Test
    void comparesNamesIgnoringCase() {
        assertThat(new VenueName("Sea View").sameAs(new VenueName("sea view"))).isTrue();
        assertThat(new VenueName("Sea View").sameAs(new VenueName("Old mill"))).isFalse();
    }

    @Test
    void countsTheLengthInCodePoints() {
        String eighty = "\ud83d\ude00".repeat(80);

        assertThat(new VenueName(eighty).value()).isEqualTo(eighty);
        assertThatThrownBy(() -> new VenueName(eighty + "\ud83d\ude00"))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("TOO_LONG"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Sea\u202eview", "Sea\u200bview", "Sea\u2066view", "Sea\ud800view", "Sea\udc00view",
            "Seaview\ud83d"})
    void rejectsFormatAndLoneSurrogateCharacters(String value) {
        assertThatThrownBy(() -> new VenueName(value))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("name");
                    assertThat(failure.code()).isEqualTo("INVALID_FORMAT");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc\u0000def", "abc\u0007", "\u001bboo", "line\nbreak", "tab\there"})
    void rejectsControlCharacters(String value) {
        assertThatThrownBy(() -> new VenueName(value))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("name");
                    assertThat(failure.code()).isEqualTo("INVALID_FORMAT");
                });
    }
}
