package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventEditTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 9, 30);
    private static final Instant AT = Instant.parse("2030-05-10T07:30:00Z");
    private static final LocalDate MONDAY = LocalDate.of(2030, 5, 13);
    private static final LocalDate TUESDAY = LocalDate.of(2030, 5, 14);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(20, 30));
    private static final TimeSlot LATER = new TimeSlot(LocalTime.of(20, 0), LocalTime.of(21, 30));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final Map<CommunityId, Integer> NUMBERS = Map.of(OWN, 7, OTHER, 3);
    private static final Actor MODERATOR = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private static final Actor ADMINISTRATOR = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, OWN);
    private static final EventPlace ROOM = new EventPlace.RoomPlace(new RoomId(UUID.randomUUID()));
    private static final EventPlace OTHER_ROOM = new EventPlace.RoomPlace(new RoomId(UUID.randomUUID()));
    private static final EventTitle PALABRA = new EventTitle("Palabra");

    private static WordContent readings(String text, SeriesId series) {
        return new WordContent(new Readings(text), series);
    }

    private static Event word(SeriesId series) {
        return Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, OWN, PALABRA,
                new EventSchedule.SingleDay(MONDAY, SLOT), ROOM, readings("Psalm 1", series), null, null, AT, 0L);
    }

    private static Event eucharist(Set<CommunityId> participants, CommunityId holder) {
        return Event.restore(new EventId(UUID.randomUUID()), EventType.EUCHARIST, holder,
                new EventTitle("Vigil"), new EventSchedule.SingleDay(SATURDAY, SLOT), ROOM,
                new EucharistContent(participants, holder), null, null, AT, 0L);
    }

    private static void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void changingOnlyTheTextsReturnsTextsOnly() {
        Event event = word(null);

        EditOutcome outcome = event.edit(MODERATOR, new EventTitle("Penitencial"), event.schedule(), event.place(),
                readings("Psalm 2", null), NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.TextsOnly());
        assertThat(event.title()).isEqualTo(new EventTitle("Penitencial"));
        assertThat(((WordContent) event.content()).readings()).isEqualTo(new Readings("Psalm 2"));
    }

    @Test
    void changingTheDayReturnsRescheduled() {
        Event event = word(null);
        EventSchedule moved = new EventSchedule.SingleDay(TUESDAY, SLOT);

        EditOutcome outcome = event.edit(MODERATOR, PALABRA, moved, ROOM, event.content(), NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.Rescheduled(moved, ROOM));
        assertThat(event.schedule()).isEqualTo(moved);
    }

    @Test
    void changingTheSlotOrThePlaceReturnsRescheduled() {
        Event event = word(null);
        EventSchedule later = new EventSchedule.SingleDay(MONDAY, LATER);

        assertThat(event.edit(MODERATOR, PALABRA, later, ROOM, event.content(), NOW))
                .isEqualTo(new EditOutcome.Rescheduled(later, ROOM));
        assertThat(event.edit(MODERATOR, PALABRA, later, OTHER_ROOM, event.content(), NOW))
                .isEqualTo(new EditOutcome.Rescheduled(later, OTHER_ROOM));
    }

    @Test
    void changingTheHolderOfAnEucharistReturnsHolderChangedAndMovesTheOwner() {
        Event event = eucharist(Set.of(OWN, OTHER), OWN);
        EucharistContent withoutOwn = ((EucharistContent) event.content()).withParticipants(ADMINISTRATOR,
                Set.of(OTHER), NUMBERS);

        EditOutcome outcome = event.edit(ADMINISTRATOR, event.title(), event.schedule(), event.place(), withoutOwn,
                NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.HolderChanged(OTHER));
        assertThat(event.communityId()).isEqualTo(OTHER);
    }

    @Test
    void reschedulingWinsOverAHolderChange() {
        Event event = eucharist(Set.of(OWN, OTHER), OWN);
        EucharistContent withoutOwn = ((EucharistContent) event.content()).withParticipants(ADMINISTRATOR,
                Set.of(OTHER), NUMBERS);
        EventSchedule moved = new EventSchedule.SingleDay(SATURDAY, LATER);

        EditOutcome outcome = event.edit(ADMINISTRATOR, event.title(), moved, event.place(), withoutOwn, NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.Rescheduled(moved, ROOM));
    }

    @Test
    void anEucharistKeepsItsOwnerWhenOnlyParticipantsChange() {
        Event event = eucharist(Set.of(OWN), OWN);
        EucharistContent grown = ((EucharistContent) event.content()).withParticipants(MODERATOR, Set.of(OWN, OTHER),
                NUMBERS);

        EditOutcome outcome = event.edit(MODERATOR, event.title(), event.schedule(), event.place(), grown, NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.TextsOnly());
        assertThat(event.communityId()).isEqualTo(OWN);
    }

    @Test
    void anEventThatHasStartedCannotBeEdited() {
        Event event = word(null);

        assertThatThrownBy(() -> event.edit(MODERATOR, PALABRA, event.schedule(), ROOM, event.content(),
                LocalDateTime.of(2030, 5, 13, 19, 0))).isInstanceOf(EventAlreadyStarted.class);
        assertThatThrownBy(() -> event.editTexts(MODERATOR, PALABRA, Optional.of(new Readings("Psalm 3")),
                LocalDateTime.of(2030, 5, 13, 19, 0))).isInstanceOf(EventAlreadyStarted.class);
    }

    @Test
    void theFinalStateMustFollowTheRulesOfTheType() {
        Event event = word(null);

        assertInvalid(() -> event.edit(MODERATOR, PALABRA, new EventSchedule.SingleDay(SATURDAY, SLOT), ROOM,
                event.content(), NOW), "date", "DAY_NOT_ALLOWED");
        assertInvalid(() -> event.edit(MODERATOR, new EventTitle("Vigil"), event.schedule(), ROOM, event.content(),
                NOW), "title", "TITLE_NOT_ALLOWED");
        assertInvalid(() -> event.edit(MODERATOR, PALABRA, event.schedule(), new EventPlace.NoPlace(),
                event.content(), NOW), "place", "PLACE_REQUIRED");
    }

    @Test
    void theNewStartMustBeInTheFuture() {
        Event event = word(null);

        assertInvalid(() -> event.edit(MODERATOR, PALABRA,
                new EventSchedule.SingleDay(LocalDate.of(2030, 5, 10), new TimeSlot(LocalTime.of(9, 0),
                        LocalTime.of(10, 0))), ROOM, event.content(), NOW), "startTime", "START_NOT_IN_FUTURE");
    }

    @Test
    void theTypeCannotChangeThroughTheContent() {
        Event event = word(null);

        assertInvalid(() -> event.edit(MODERATOR, PALABRA, event.schedule(), ROOM, new PassageContent(), NOW),
                "readings", "REQUIRED");
        assertThat(event.type()).isEqualTo(EventType.WORD);
    }

    @Test
    void aSeriesOccurrenceKeepsItsDayItsSlotAndItsRoom() {
        Event event = word(new SeriesId(UUID.randomUUID()));

        assertThatThrownBy(() -> event.edit(MODERATOR, PALABRA, new EventSchedule.SingleDay(TUESDAY, SLOT), ROOM,
                event.content(), NOW)).isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> event.edit(MODERATOR, PALABRA, new EventSchedule.SingleDay(MONDAY, LATER), ROOM,
                event.content(), NOW)).isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> event.edit(MODERATOR, PALABRA, event.schedule(), OTHER_ROOM, event.content(), NOW))
                .isInstanceOf(SeriesScheduleLocked.class);
    }

    @Test
    void aSeriesOccurrenceAcceptsTextChanges() {
        SeriesId series = new SeriesId(UUID.randomUUID());
        Event event = word(series);

        EditOutcome outcome = event.edit(MODERATOR, new EventTitle("Penitencial"), event.schedule(), ROOM,
                readings("Psalm 9", series), NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.TextsOnly());
        assertThat(event.isSeriesOccurrence()).isTrue();
    }

    @Test
    void aWordWithoutSeriesIsNotAnOccurrence() {
        assertThat(word(null).isSeriesOccurrence()).isFalse();
    }

    @Test
    void editTextsChangesTheTitleAndReadingsKeepingTheSeries() {
        SeriesId series = new SeriesId(UUID.randomUUID());
        Event event = word(series);

        event.editTexts(MODERATOR, new EventTitle("Penitencial"), Optional.of(new Readings("Psalm 5")), NOW);

        assertThat(event.title()).isEqualTo(new EventTitle("Penitencial"));
        assertThat(event.content()).isEqualTo(readings("Psalm 5", series));
    }

    @Test
    void editTextsWithoutReadingsKeepsTheCurrentOnes() {
        SeriesId series = new SeriesId(UUID.randomUUID());
        Event event = word(series);

        event.editTexts(MODERATOR, new EventTitle("Penitencial"), Optional.empty(), NOW);

        assertThat(event.title()).isEqualTo(new EventTitle("Penitencial"));
        assertThat(event.content()).isEqualTo(readings("Psalm 1", series));
    }

    @Test
    void aSeriesScheduleClaimMatchingTheCurrentOneOrEmptyIsAccepted() {
        Event event = word(new SeriesId(UUID.randomUUID()));

        event.requireSeriesScheduleUnchanged(SeriesScheduleClaim.none());
        event.requireSeriesScheduleUnchanged(new SeriesScheduleClaim(MONDAY, SLOT.start(), SLOT.end(), ROOM));
    }

    @Test
    void aSeriesScheduleClaimDifferingInAnyPartIsLocked() {
        Event event = word(new SeriesId(UUID.randomUUID()));

        assertThatThrownBy(() -> event.requireSeriesScheduleUnchanged(
                new SeriesScheduleClaim(TUESDAY, null, null, null))).isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> event.requireSeriesScheduleUnchanged(
                new SeriesScheduleClaim(null, LATER.start(), null, null))).isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> event.requireSeriesScheduleUnchanged(
                new SeriesScheduleClaim(null, null, LATER.end(), null))).isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> event.requireSeriesScheduleUnchanged(
                new SeriesScheduleClaim(null, null, null, OTHER_ROOM))).isInstanceOf(SeriesScheduleLocked.class);
    }

    @Test
    void editTextsAppliesTheWordTitleRule() {
        Event event = word(null);

        assertInvalid(() -> event.editTexts(MODERATOR, new EventTitle("Vigil"), Optional.of(new Readings("Psalm 5")), NOW),
                "title", "TITLE_NOT_ALLOWED");
    }

    @Test
    void editTextsOnlyAppliesToWords() {
        Event event = eucharist(Set.of(OWN), OWN);

        assertInvalid(() -> event.editTexts(MODERATOR, PALABRA, Optional.of(new Readings("Psalm 5")), NOW), "readings",
                "FIELD_NOT_ALLOWED");
    }

    @Test
    void aModeratorOfAnotherCommunityCannotEdit() {
        Event event = word(null);
        Actor stranger = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OTHER);

        assertThatThrownBy(() -> event.edit(stranger, PALABRA, event.schedule(), ROOM, event.content(), NOW))
                .isInstanceOf(EventNotFound.class);
    }

    @Test
    void aRegisteredUserCannotEditEvenTheirOwnCommunity() {
        Event event = word(null);
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);

        assertThatThrownBy(() -> event.edit(registered, PALABRA, event.schedule(), ROOM, event.content(), NOW))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void aParticipantModeratorOfAnEucharistCanEditIt() {
        Event event = eucharist(Set.of(OTHER, OWN), OTHER);
        EucharistContent grown = ((EucharistContent) event.content()).withParticipants(MODERATOR, Set.of(OTHER, OWN),
                NUMBERS);

        EditOutcome outcome = event.edit(MODERATOR, new EventTitle("Vigil 2"), event.schedule(), ROOM, grown, NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.TextsOnly());
    }

    @Test
    void aLegacyConvivenceCanOnlyBeEditedMeetingEveryRule() {
        LocalDate sunday = LocalDate.of(2030, 5, 19);
        Event legacy = Event.restore(new EventId(UUID.randomUUID()), EventType.CONVIVENCE, OWN,
                new EventTitle("Day trip"), new EventSchedule.SingleDay(sunday, SLOT), ROOM,
                ConvivenceContent.restore(null, null), null, null, AT, 0L);

        assertInvalid(() -> legacy.edit(MODERATOR, new EventTitle("Day trip 2"), legacy.schedule(), ROOM,
                legacy.content(), NOW), "body", "REQUIRED");

        EditOutcome outcome = legacy.edit(MODERATOR, new EventTitle("Day trip 2"), legacy.schedule(), ROOM,
                ConvivenceContent.of(new ConvivenceBody("Food"), new Price(new BigDecimal("12.50"))), NOW);

        assertThat(outcome).isEqualTo(new EditOutcome.TextsOnly());
    }

    @Test
    void deletingIsAllowedToTheManagersEvenWhenTheEventHasStarted() {
        Event started = Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, OWN, PALABRA,
                new EventSchedule.SingleDay(LocalDate.of(2030, 5, 1), SLOT), ROOM, readings("Psalm 1", null), null,
                null, AT, 0L);

        started.requireDeletableBy(MODERATOR);
        started.requireDeletableBy(ADMINISTRATOR);
        assertThatThrownBy(() -> started.requireDeletableBy(new Actor(new UserId(UUID.randomUUID()),
                ActorRole.MODERATOR, OTHER))).isInstanceOf(EventNotFound.class);
        assertThatThrownBy(() -> started.requireDeletableBy(new Actor(new UserId(UUID.randomUUID()),
                ActorRole.REGISTERED, OWN))).isInstanceOf(AgendaForbidden.class);
    }
}
