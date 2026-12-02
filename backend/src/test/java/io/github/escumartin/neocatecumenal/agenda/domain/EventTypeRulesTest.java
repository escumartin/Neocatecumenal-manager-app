package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EventTypeRulesTest {

    private static final LocalDate MONDAY = LocalDate.of(2030, 5, 13);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(20, 30));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final EventPlace ROOM = new EventPlace.RoomPlace(new RoomId(UUID.randomUUID()));
    private static final EventPlace HOTEL = new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.HOTEL);
    private static final EventPlace RESTAURANT = new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()),
            VenueKind.RESTAURANT);
    private static final EventPlace NONE = new EventPlace.NoPlace();
    private static final EventTitle TITLE = new EventTitle("Gathering");
    private static final EventTitle WORD_TITLE = new EventTitle("Palabra");
    private static final EventContent EUCHARIST = new EucharistContent(Set.of(OWN), OWN);
    private static final EventContent WORD = new WordContent(new Readings("Psalm 1"), null);
    private static final EventContent CONVIVENCE = ConvivenceContent.of(new ConvivenceBody("Bring food"),
            new Price(new BigDecimal("15.00")));
    private static final EventContent PASSAGE = new PassageContent();

    private static LocalDate dayOf(DayOfWeek day) {
        return MONDAY.plusDays(day.ordinal());
    }

    private static EventSchedule single(DayOfWeek day) {
        return new EventSchedule.SingleDay(dayOf(day), SLOT);
    }

    private static void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    private static void validate(EventType type, EventTitle title, EventSchedule schedule, EventPlace place,
            EventContent content) {
        EventTypeRules.of(type).validate(title, schedule, place, content);
    }

    private static void assertOnlyDaysAllowed(EventType type, EventTitle title, EventPlace place, EventContent content,
            Set<DayOfWeek> allowed) {
        for (DayOfWeek day : DayOfWeek.values()) {
            if (allowed.contains(day)) {
                assertThatCode(() -> validate(type, title, single(day), place, content)).doesNotThrowAnyException();
            } else {
                assertInvalid(() -> validate(type, title, single(day), place, content), "date", "DAY_NOT_ALLOWED");
            }
        }
    }

    @Test
    void eucharistIsOnlyOnSaturdays() {
        assertOnlyDaysAllowed(EventType.EUCHARIST, TITLE, ROOM, EUCHARIST, EnumSet.of(DayOfWeek.SATURDAY));
    }

    @Test
    void wordIsOnlyFromMondayToFriday() {
        assertOnlyDaysAllowed(EventType.WORD, WORD_TITLE, ROOM, WORD,
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
    }

    @Test
    void aSingleDayConvivenceIsOnlyOnSundays() {
        assertOnlyDaysAllowed(EventType.CONVIVENCE, TITLE, NONE, CONVIVENCE, EnumSet.of(DayOfWeek.SUNDAY));
    }

    @Test
    void aWeekendConvivenceGoesFromSaturdayToTheFollowingSunday() {
        LocalDate saturday = dayOf(DayOfWeek.SATURDAY);

        assertThatCode(() -> validate(EventType.CONVIVENCE, TITLE,
                new EventSchedule.FullDays(saturday, saturday.plusDays(1)), HOTEL, CONVIVENCE))
                .doesNotThrowAnyException();
        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE,
                new EventSchedule.FullDays(saturday.minusDays(1), saturday.plusDays(1)), HOTEL, CONVIVENCE),
                "date", "DAY_NOT_ALLOWED");
        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE,
                new EventSchedule.FullDays(saturday, saturday.plusDays(8)), HOTEL, CONVIVENCE),
                "endDate", "DAY_NOT_ALLOWED");
    }

    @ParameterizedTest
    @EnumSource(value = DayOfWeek.class, names = {"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "SUNDAY"})
    void aPassageCannotStartOnTheOtherDaysOfTheWeek(DayOfWeek day) {
        LocalDate start = dayOf(day);

        assertInvalid(() -> validate(EventType.PASSAGE, TITLE,
                new EventSchedule.FullDays(start, start.plusDays(1)), HOTEL, PASSAGE), "date", "DAY_NOT_ALLOWED");
    }

    @Test
    void aPassageGoesFromFridayOrSaturdayToTheFollowingSunday() {
        LocalDate friday = dayOf(DayOfWeek.FRIDAY);
        LocalDate saturday = dayOf(DayOfWeek.SATURDAY);

        assertThatCode(() -> validate(EventType.PASSAGE, TITLE,
                new EventSchedule.FullDays(friday, friday.plusDays(2)), HOTEL, PASSAGE)).doesNotThrowAnyException();
        assertThatCode(() -> validate(EventType.PASSAGE, TITLE,
                new EventSchedule.FullDays(saturday, saturday.plusDays(1)), HOTEL, PASSAGE))
                .doesNotThrowAnyException();
        assertInvalid(() -> validate(EventType.PASSAGE, TITLE,
                new EventSchedule.FullDays(friday, friday.plusDays(1)), HOTEL, PASSAGE), "endDate", "DAY_NOT_ALLOWED");
    }

    @Test
    void aPassageCannotBeASingleDay() {
        assertInvalid(() -> validate(EventType.PASSAGE, TITLE, single(DayOfWeek.FRIDAY), HOTEL, PASSAGE),
                "startTime", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWordCannotBeFullDays() {
        LocalDate saturday = dayOf(DayOfWeek.SATURDAY);

        assertInvalid(() -> validate(EventType.WORD, WORD_TITLE,
                new EventSchedule.FullDays(saturday, saturday.plusDays(1)), ROOM, WORD), "endDate",
                "FIELD_NOT_ALLOWED");
    }

    @Test
    void anEucharistCannotBeFullDays() {
        LocalDate saturday = dayOf(DayOfWeek.SATURDAY);

        assertInvalid(() -> validate(EventType.EUCHARIST, TITLE,
                new EventSchedule.FullDays(saturday, saturday.plusDays(1)), ROOM, EUCHARIST), "endDate",
                "FIELD_NOT_ALLOWED");
    }

    @Test
    void anEucharistAcceptsAnyKindOfPlaceOrNone() {
        for (EventPlace place : new EventPlace[] {NONE, ROOM, HOTEL, RESTAURANT}) {
            assertThatCode(() -> validate(EventType.EUCHARIST, TITLE, single(DayOfWeek.SATURDAY), place, EUCHARIST))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    void aWordRequiresARoomAndRefusesVenues() {
        assertInvalid(() -> validate(EventType.WORD, WORD_TITLE, single(DayOfWeek.MONDAY), NONE, WORD), "place",
                "PLACE_REQUIRED");
        assertInvalid(() -> validate(EventType.WORD, WORD_TITLE, single(DayOfWeek.MONDAY), HOTEL, WORD), "place",
                "PLACE_NOT_ALLOWED");
        assertInvalid(() -> validate(EventType.WORD, WORD_TITLE, single(DayOfWeek.MONDAY), RESTAURANT, WORD), "place",
                "PLACE_NOT_ALLOWED");
    }

    @Test
    void aSingleDayConvivenceAcceptsAnyPlaceOrNone() {
        for (EventPlace place : new EventPlace[] {NONE, ROOM, HOTEL, RESTAURANT}) {
            assertThatCode(() -> validate(EventType.CONVIVENCE, TITLE, single(DayOfWeek.SUNDAY), place, CONVIVENCE))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    void aWeekendConvivenceRequiresAHotelOrRestaurantAndRefusesARoom() {
        LocalDate saturday = dayOf(DayOfWeek.SATURDAY);
        EventSchedule weekend = new EventSchedule.FullDays(saturday, saturday.plusDays(1));

        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE, weekend, NONE, CONVIVENCE), "place",
                "PLACE_REQUIRED");
        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE, weekend, ROOM, CONVIVENCE), "place",
                "PLACE_NOT_ALLOWED");
        assertThatCode(() -> validate(EventType.CONVIVENCE, TITLE, weekend, HOTEL, CONVIVENCE))
                .doesNotThrowAnyException();
        assertThatCode(() -> validate(EventType.CONVIVENCE, TITLE, weekend, RESTAURANT, CONVIVENCE))
                .doesNotThrowAnyException();
    }

    @Test
    void aPassageRequiresAHotelAndRefusesEverythingElse() {
        LocalDate friday = dayOf(DayOfWeek.FRIDAY);
        EventSchedule weekend = new EventSchedule.FullDays(friday, friday.plusDays(2));

        assertInvalid(() -> validate(EventType.PASSAGE, TITLE, weekend, NONE, PASSAGE), "place", "PLACE_REQUIRED");
        assertInvalid(() -> validate(EventType.PASSAGE, TITLE, weekend, ROOM, PASSAGE), "place", "PLACE_NOT_ALLOWED");
        assertInvalid(() -> validate(EventType.PASSAGE, TITLE, weekend, RESTAURANT, PASSAGE), "place",
                "PLACE_NOT_ALLOWED");
        assertThatCode(() -> validate(EventType.PASSAGE, TITLE, weekend, HOTEL, PASSAGE)).doesNotThrowAnyException();
    }

    @Test
    void contentOfAnotherTypeIsNotAllowed() {
        LocalDate friday = dayOf(DayOfWeek.FRIDAY);
        EventSchedule weekend = new EventSchedule.FullDays(friday, friday.plusDays(2));

        assertInvalid(() -> validate(EventType.PASSAGE, TITLE, weekend, HOTEL, WORD), "readings",
                "FIELD_NOT_ALLOWED");
        assertInvalid(() -> validate(EventType.PASSAGE, TITLE, weekend, HOTEL, CONVIVENCE), "body",
                "FIELD_NOT_ALLOWED");
        assertInvalid(() -> validate(EventType.WORD, WORD_TITLE, single(DayOfWeek.MONDAY), ROOM, CONVIVENCE), "body",
                "FIELD_NOT_ALLOWED");
        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE, single(DayOfWeek.SUNDAY), NONE, EUCHARIST),
                "participantCommunityIds", "FIELD_NOT_ALLOWED");
    }

    @Test
    void missingContentOfTheOwnTypeIsRequired() {
        assertInvalid(() -> validate(EventType.WORD, WORD_TITLE, single(DayOfWeek.MONDAY), ROOM, PASSAGE),
                "readings", "REQUIRED");
        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE, single(DayOfWeek.SUNDAY), NONE, PASSAGE), "body",
                "REQUIRED");
        assertInvalid(() -> validate(EventType.EUCHARIST, TITLE, single(DayOfWeek.SATURDAY), NONE, PASSAGE),
                "participantCommunityIds", "REQUIRED");
    }

    @Test
    void aWordTitleMustBePalabraOrPenitencialIgnoringCase() {
        assertThatCode(() -> validate(EventType.WORD, new EventTitle("PENITENCIAL"), single(DayOfWeek.MONDAY), ROOM,
                WORD)).doesNotThrowAnyException();
        assertInvalid(() -> validate(EventType.WORD, new EventTitle("Vigil"), single(DayOfWeek.MONDAY), ROOM, WORD),
                "title", "TITLE_NOT_ALLOWED");
    }

    @Test
    void otherTypesAcceptAnyTitle() {
        assertThatCode(() -> validate(EventType.EUCHARIST, new EventTitle("Vigil"), single(DayOfWeek.SATURDAY), NONE,
                EUCHARIST)).doesNotThrowAnyException();
    }

    @Test
    void aSingleDayConvivenceNeedsItsBodyAndPrice() {
        EventContent withoutPrice = ConvivenceContent.restore(new ConvivenceBody("Bring food"), null);
        EventContent withoutBody = ConvivenceContent.restore(null, new Price(BigDecimal.ONE));

        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE, single(DayOfWeek.SUNDAY), NONE, withoutPrice),
                "price", "REQUIRED");
        assertInvalid(() -> validate(EventType.CONVIVENCE, TITLE, single(DayOfWeek.SUNDAY), NONE, withoutBody),
                "body", "REQUIRED");
    }
}
