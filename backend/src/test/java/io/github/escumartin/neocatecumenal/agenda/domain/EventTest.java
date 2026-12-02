package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 9, 30);
    private static final Instant AT = Instant.parse("2030-05-10T07:30:00Z");
    private static final LocalDate TOMORROW = LocalDate.of(2030, 5, 11);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final Actor MODERATOR = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, COMMUNITY);

    private static final LocalDate MONDAY = LocalDate.of(2030, 5, 13);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final EventPlace ROOM = new EventPlace.RoomPlace(new RoomId(UUID.randomUUID()));
    private static final EventContent WORD = new WordContent(new Readings("Psalm 1"), null);

    private static Event eventOn(LocalDate date, TimeSlot slot) {
        return Event.create(new EventId(UUID.randomUUID()), MODERATOR, COMMUNITY, EventType.WORD,
                new EventTitle("Palabra"), new EventSchedule.SingleDay(date, slot), ROOM, WORD, null, NOW, AT);
    }

    private static void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, exception -> {
            assertThat(exception.field()).isEqualTo(field);
            assertThat(exception.code()).isEqualTo(code);
        });
    }

    @Test
    void titleOfOneCharacterIsValid() {
        assertThat(new EventTitle("A").value()).isEqualTo("A");
    }

    @Test
    void titleOfOneHundredAndTwentyCharactersIsValid() {
        assertThat(new EventTitle("x".repeat(120)).value()).hasSize(120);
    }

    @Test
    void titleOfOneHundredAndTwentyOneCharactersIsTooLong() {
        assertInvalid(() -> new EventTitle("x".repeat(121)), "title", "TOO_LONG");
    }

    @Test
    void blankTitleIsRequired() {
        assertInvalid(() -> new EventTitle("   "), "title", "REQUIRED");
    }

    @Test
    void nullTitleIsRequired() {
        assertInvalid(() -> new EventTitle(null), "title", "REQUIRED");
    }

    @Test
    void titleIsStripped() {
        assertThat(new EventTitle("  Opening word  ").value()).isEqualTo("Opening word");
    }

    @Test
    void titleLengthCountsCodePoints() {
        assertThat(new EventTitle("😀".repeat(120)).value()).isNotBlank();
    }

    @Test
    void slotEndMustBeAfterStart() {
        assertInvalid(() -> new TimeSlot(LocalTime.of(20, 0), LocalTime.of(18, 0)), "endTime",
                "END_NOT_AFTER_START");
    }

    @Test
    void slotWithEqualStartAndEndIsInvalid() {
        assertInvalid(() -> new TimeSlot(LocalTime.of(18, 0), LocalTime.of(18, 0)), "endTime",
                "END_NOT_AFTER_START");
    }

    @Test
    void slotRejectsSecondsPrecision() {
        assertInvalid(() -> new TimeSlot(LocalTime.of(18, 0, 30), LocalTime.of(20, 0)), "startTime",
                "INVALID_FORMAT");
    }

    @Test
    void createdEventKeepsItsData() {
        EventId id = new EventId(UUID.randomUUID());
        EventBookingRef booking = new EventBookingRef.RoomBookingRef(new BookingRequestId(UUID.randomUUID()),
                Optional.empty());

        Event event = Event.create(id, MODERATOR, COMMUNITY, EventType.WORD, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(MONDAY, SLOT), ROOM, WORD, booking, NOW, AT);

        assertThat(event.id()).isEqualTo(id);
        assertThat(event.communityId()).isEqualTo(COMMUNITY);
        assertThat(event.type()).isEqualTo(EventType.WORD);
        assertThat(event.title()).isEqualTo(new EventTitle("Palabra"));
        assertThat(event.schedule()).isEqualTo(new EventSchedule.SingleDay(MONDAY, SLOT));
        assertThat(event.place()).isEqualTo(ROOM);
        assertThat(event.content()).isEqualTo(WORD);
        assertThat(event.booking()).contains(booking);
        assertThat(event.createdBy()).contains(MODERATOR.userId());
        assertThat(event.createdAt()).isEqualTo(AT);
        assertThat(event.version()).isZero();
    }

    @Test
    void anEventWithoutPlaceHasNoBooking() {
        Event event = Event.create(new EventId(UUID.randomUUID()), MODERATOR, COMMUNITY, EventType.EUCHARIST,
                new EventTitle("Vigil"), new EventSchedule.SingleDay(SATURDAY, SLOT), new EventPlace.NoPlace(),
                new EucharistContent(Set.of(COMMUNITY), COMMUNITY), null, NOW, AT);

        assertThat(event.booking()).isEmpty();
    }

    @Test
    void anEucharistBelongsToItsHolder() {
        CommunityId other = new CommunityId(UUID.randomUUID());
        Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, COMMUNITY);

        Event event = Event.create(new EventId(UUID.randomUUID()), administrator, COMMUNITY, EventType.EUCHARIST,
                new EventTitle("Vigil"), new EventSchedule.SingleDay(SATURDAY, SLOT), new EventPlace.NoPlace(),
                new EucharistContent(Set.of(COMMUNITY, other), other), null, NOW, AT);

        assertThat(event.communityId()).isEqualTo(other);
    }

    @Test
    void aRegisteredUserCannotCreateEvents() {
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, COMMUNITY);

        assertThatThrownBy(() -> Event.create(new EventId(UUID.randomUUID()), registered, COMMUNITY, EventType.WORD,
                new EventTitle("Palabra"), new EventSchedule.SingleDay(MONDAY, SLOT), ROOM, WORD, null, NOW, AT))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void aModeratorCannotCreateForAnotherCommunity() {
        assertThatThrownBy(() -> Event.create(new EventId(UUID.randomUUID()), MODERATOR,
                new CommunityId(UUID.randomUUID()), EventType.WORD, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(MONDAY, SLOT), ROOM, WORD, null, NOW, AT))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void creationAppliesTheRulesOfTheType() {
        assertInvalid(() -> Event.create(new EventId(UUID.randomUUID()), MODERATOR, COMMUNITY, EventType.WORD,
                new EventTitle("Palabra"), new EventSchedule.SingleDay(SATURDAY, SLOT), ROOM, WORD, null, NOW, AT),
                "date", "DAY_NOT_ALLOWED");
    }

    @Test
    void startLaterTodayIsInTheFuture() {
        Event event = eventOn(LocalDate.of(2030, 5, 10), new TimeSlot(LocalTime.of(9, 31), LocalTime.of(10, 0)));

        assertThat(event.schedule().firstDate()).isEqualTo(LocalDate.of(2030, 5, 10));
    }

    @Test
    void startExactlyNowIsNotInTheFuture() {
        assertInvalid(() -> eventOn(LocalDate.of(2030, 5, 10), new TimeSlot(LocalTime.of(9, 30), LocalTime.of(10, 0))),
                "startTime", "START_NOT_IN_FUTURE");
    }

    @Test
    void startInThePastIsNotInTheFuture() {
        assertInvalid(() -> eventOn(LocalDate.of(2030, 5, 9), SLOT), "startTime", "START_NOT_IN_FUTURE");
    }

    @Test
    void aFullDaysEventStartingTodayIsNotInTheFuture() {
        LocalDate saturday = LocalDate.of(2030, 5, 11);

        assertInvalid(() -> Event.create(new EventId(UUID.randomUUID()), MODERATOR, COMMUNITY, EventType.CONVIVENCE,
                new EventTitle("Weekend"), new EventSchedule.FullDays(saturday, saturday.plusDays(1)),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.HOTEL),
                ConvivenceContent.of(new ConvivenceBody("Food"), new Price(BigDecimal.ONE)), null,
                LocalDateTime.of(2030, 5, 11, 8, 0), AT), "date", "START_NOT_IN_FUTURE");
    }

    @Test
    void restoredEventWithoutCreatorHasNoCreatedBy() {
        Event restored = Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, COMMUNITY,
                new EventTitle("Palabra"), new EventSchedule.SingleDay(MONDAY, SLOT), ROOM, WORD, null, null, AT, 3L);

        assertThat(restored.createdBy()).isEmpty();
        assertThat(restored.version()).isEqualTo(3L);
    }

    @Test
    void aRestoredLegacyEventIsNotRevalidated() {
        Event legacy = Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, COMMUNITY,
                new EventTitle("Opening word"), new EventSchedule.SingleDay(SATURDAY, SLOT), ROOM,
                new WordContent(null, null), null, null, AT, 0L);

        assertThat(legacy.schedule().firstDate()).isEqualTo(SATURDAY);
    }

    @Test
    void eventTypesAreTheFourOnes() {
        assertThat(EventType.values()).containsExactly(EventType.WORD, EventType.CONVIVENCE, EventType.EUCHARIST,
                EventType.PASSAGE);
    }

    @Test
    void attachAndDetachChangeTheBooking() {
        Event event = eventOn(MONDAY, SLOT);
        EventBookingRef ref = new EventBookingRef.VenueBookingRef(new VenueBookingId(UUID.randomUUID()));

        event.attach(ref);
        assertThat(event.booking()).contains(ref);

        event.detachBooking();
        assertThat(event.booking()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc\u0000def", "abc\u0007", "\u001bboo", "line\nbreak", "tab\there"})
    void titleWithControlCharactersIsInvalidFormat(String value) {
        assertInvalid(() -> new EventTitle(value), "title", "INVALID_FORMAT");
    }
}
