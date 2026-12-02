package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class EventContentTest {

    private static void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"palabra", "PALABRA", "Palabra", " penitencial ", "Penitencial"})
    void wordTitleAcceptsPalabraAndPenitencialIgnoringCase(String title) {
        WordTitle.require(new EventTitle(title));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Vigil", "Palabras", "pal abra", "Convivencia"})
    void wordTitleRefusesAnyOtherTitle(String title) {
        assertInvalid(() -> WordTitle.require(new EventTitle(title)), "title", "TITLE_NOT_ALLOWED");
    }

    @Test
    void eventTitleKeepsBetweenOneAndOneHundredTwentyCharactersTrimmed() {
        assertThat(new EventTitle("  Gathering ").value()).isEqualTo("Gathering");
        assertThat(new EventTitle("x".repeat(120)).value()).hasSize(120);
        assertInvalid(() -> new EventTitle("x".repeat(121)), "title", "TOO_LONG");
        assertInvalid(() -> new EventTitle(" "), "title", "REQUIRED");
    }

    @Test
    void readingsKeepBetweenOneAndOneThousandCharactersTrimmed() {
        assertThat(new Readings("  Psalm 1  ").value()).isEqualTo("Psalm 1");
        assertThat(new Readings("x".repeat(1000)).value()).hasSize(1000);
        assertInvalid(() -> new Readings("x".repeat(1001)), "readings", "TOO_LONG");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void readingsAreRequired(String value) {
        assertInvalid(() -> new Readings(value), "readings", "REQUIRED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Psalm\u00001", "Psalm\u00071", "Psalm\u001b1"})
    void readingsRejectControlCharacters(String value) {
        assertInvalid(() -> new Readings(value), "readings", "INVALID_FORMAT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bring\u0000food", "Bring\u0007food", "Bring\u001bfood"})
    void convivenceBodyRejectsControlCharacters(String value) {
        assertInvalid(() -> new ConvivenceBody(value), "body", "INVALID_FORMAT");
    }

    @Test
    void readingsAndBodyKeepLineBreaksAndTabs() {
        assertThat(new Readings("Psalm 1\n\tPsalm 2\r\nPsalm 3").value()).contains("\n").contains("\t");
        assertThat(new ConvivenceBody("Bring food\nand drinks").value()).contains("\n");
    }

    @Test
    void convivenceBodyKeepsBetweenOneAndTwoThousandCharactersTrimmed() {
        assertThat(new ConvivenceBody(" Bring food ").value()).isEqualTo("Bring food");
        assertThat(new ConvivenceBody("x".repeat(2000)).value()).hasSize(2000);
        assertInvalid(() -> new ConvivenceBody("x".repeat(2001)), "body", "TOO_LONG");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void convivenceBodyIsRequired(String value) {
        assertInvalid(() -> new ConvivenceBody(value), "body", "REQUIRED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "15", "15.00", "15.5", "99999.99"})
    void priceAcceptsNonNegativeAmountsUpToTwoDecimalsAndNinetyNineThousand(String euros) {
        assertThat(new Price(new BigDecimal(euros)).euros()).isEqualByComparingTo(euros);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "-1", "15.001", "100000.00", "100000"})
    void priceRefusesNegativeTooPreciseOrTooBigAmounts(String euros) {
        assertInvalid(() -> new Price(new BigDecimal(euros)), "price", "PRICE_INVALID");
    }

    @Test
    void priceIsRequired() {
        assertInvalid(() -> new Price(null), "price", "REQUIRED");
    }

    @Test
    void convivenceContentNeedsBodyAndPriceUnlessRestored() {
        assertInvalid(() -> ConvivenceContent.of(null, new Price(BigDecimal.ONE)), "body", "REQUIRED");
        assertInvalid(() -> ConvivenceContent.of(new ConvivenceBody("Food"), null), "price", "REQUIRED");

        ConvivenceContent legacy = ConvivenceContent.restore(null, null);

        assertThat(legacy.body()).isNull();
        assertThat(legacy.price()).isNull();
    }

    @Test
    void anEucharistHolderMustBeOneOfItsParticipants() {
        CommunityId first = new CommunityId(UUID.randomUUID());
        CommunityId stranger = new CommunityId(UUID.randomUUID());

        assertInvalid(() -> new EucharistContent(Set.of(first), stranger), "bookingCommunityId",
                "HOLDER_NOT_PARTICIPANT");
        assertThat(new EucharistContent(Set.of(first), first).participants()).containsExactly(first);
    }

    @Test
    void anEucharistNeedsAtLeastOneParticipant() {
        assertInvalid(() -> new EucharistContent(Set.of(), new CommunityId(UUID.randomUUID())),
                "participantCommunityIds", "PARTICIPANTS_REQUIRED");
    }

    @Test
    void aRestoredEucharistIsNotRevalidated() {
        CommunityId holder = new CommunityId(UUID.randomUUID());

        EucharistContent restored = EucharistContent.restore(Set.of(), holder);

        assertThat(restored.holder()).isEqualTo(holder);
    }
}
