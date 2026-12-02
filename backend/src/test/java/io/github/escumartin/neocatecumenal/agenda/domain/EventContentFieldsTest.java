package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventContentFieldsTest {

    private static final Readings READINGS = new Readings("Psalm 1");
    private static final ConvivenceBody BODY = new ConvivenceBody("Bring food");
    private static final Price PRICE = new Price(new BigDecimal("15.00"));
    private static final Set<CommunityId> PARTICIPANTS = Set.of(new CommunityId(UUID.randomUUID()));

    @Test
    void aWordTakesItsReadings() {
        EventContent content = new EventContentFields(READINGS, null, null, null).contentFor(EventType.WORD, null);

        assertThat(content).isEqualTo(new WordContent(READINGS, null));
    }

    @Test
    void aWordKeepsTheSeriesOfItsCurrentContent() {
        SeriesId series = new SeriesId(UUID.randomUUID());

        EventContent content = new EventContentFields(READINGS, null, null, null).contentFor(EventType.WORD,
                new WordContent(new Readings("Old"), series));

        assertThat(content).isEqualTo(new WordContent(READINGS, series));
    }

    @Test
    void aWordWithoutReadingsIsRequiredToHaveThem() {
        assertThatThrownBy(() -> new EventContentFields(null, null, null, null).contentFor(EventType.WORD, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("readings");
                    assertThat(failure.code()).isEqualTo("REQUIRED");
                });
    }

    @Test
    void aWordRejectsABody() {
        assertThatThrownBy(() -> new EventContentFields(READINGS, BODY, null, null).contentFor(EventType.WORD, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("body");
                    assertThat(failure.code()).isEqualTo("FIELD_NOT_ALLOWED");
                });
    }

    @Test
    void aWordRejectsAPrice() {
        assertThatThrownBy(() -> new EventContentFields(READINGS, null, PRICE, null).contentFor(EventType.WORD, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("price");
                    assertThat(failure.code()).isEqualTo("FIELD_NOT_ALLOWED");
                });
    }

    @Test
    void aWordRejectsParticipants() {
        assertThatThrownBy(() -> new EventContentFields(READINGS, null, null, PARTICIPANTS)
                .contentFor(EventType.WORD, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("participantCommunityIds");
                    assertThat(failure.code()).isEqualTo("FIELD_NOT_ALLOWED");
                });
    }

    @Test
    void aConvivenceTakesBodyAndPrice() {
        EventContent content = new EventContentFields(null, BODY, PRICE, null).contentFor(EventType.CONVIVENCE, null);

        assertThat(content).isEqualTo(ConvivenceContent.of(BODY, PRICE));
    }

    @Test
    void aConvivenceWithoutPriceIsRequiredToHaveIt() {
        assertThatThrownBy(() -> new EventContentFields(null, BODY, null, null)
                .contentFor(EventType.CONVIVENCE, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("price");
                    assertThat(failure.code()).isEqualTo("REQUIRED");
                });
    }

    @Test
    void aConvivenceRejectsReadings() {
        assertThatThrownBy(() -> new EventContentFields(READINGS, BODY, PRICE, null)
                .contentFor(EventType.CONVIVENCE, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("readings");
                    assertThat(failure.code()).isEqualTo("FIELD_NOT_ALLOWED");
                });
    }

    private static void assertRejected(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void aPassageTakesNoFields() {
        EventContent content = new EventContentFields(null, null, null, null).contentFor(EventType.PASSAGE, null);

        assertThat(content).isInstanceOf(PassageContent.class);
    }

    @Test
    void aPassageRejectsReadings() {
        assertRejected(() -> new EventContentFields(READINGS, null, null, null).contentFor(EventType.PASSAGE, null),
                "readings", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aPassageRejectsParticipants() {
        assertRejected(() -> new EventContentFields(null, null, null, PARTICIPANTS)
                .contentFor(EventType.PASSAGE, null), "participantCommunityIds", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWordRejectsABookingCommunity() {
        assertRejected(() -> new EventContentFields(READINGS, null, null, null, PARTICIPANTS.iterator().next())
                .contentFor(EventType.WORD, null), "bookingCommunityId", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aConvivenceRejectsABookingCommunity() {
        assertRejected(() -> new EventContentFields(null, BODY, PRICE, null, PARTICIPANTS.iterator().next())
                .contentFor(EventType.CONVIVENCE, null), "bookingCommunityId", "FIELD_NOT_ALLOWED");
    }

    @Test
    void anEucharistTakesItsParticipants() {
        assertThat(new EventContentFields(null, null, null, PARTICIPANTS).eucharistParticipants())
                .isEqualTo(PARTICIPANTS);
    }

    @Test
    void anEucharistWithoutParticipantsIsRejected() {
        assertRejected(() -> new EventContentFields(null, null, null, null).eucharistParticipants(),
                "participantCommunityIds", "PARTICIPANTS_REQUIRED");
    }

    @Test
    void anEucharistRejectsBodyReadingsAndPrice() {
        assertRejected(() -> new EventContentFields(READINGS, null, null, PARTICIPANTS).eucharistParticipants(),
                "readings", "FIELD_NOT_ALLOWED");
        assertRejected(() -> new EventContentFields(null, BODY, null, PARTICIPANTS).eucharistParticipants(), "body",
                "FIELD_NOT_ALLOWED");
        assertRejected(() -> new EventContentFields(null, null, PRICE, PARTICIPANTS).eucharistParticipants(),
                "price", "FIELD_NOT_ALLOWED");
    }
}
