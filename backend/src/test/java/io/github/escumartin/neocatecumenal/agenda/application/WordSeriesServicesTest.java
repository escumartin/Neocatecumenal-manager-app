package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTextsCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.service.CreateWordSeriesService;
import io.github.escumartin.neocatecumenal.agenda.application.service.DeleteEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditSeriesTextsService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingId;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleClaim;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleLocked;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.WeeklyRecurrence;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventSeriesBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.SeriesOccurrence;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WordSeriesServicesTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2031-12-10T08:30:00Z"), ZONE);
    private static final Clock AFTER_THREE_OCCURRENCES = Clock.fixed(Instant.parse("2032-01-27T12:00:00Z"), ZONE);
    private static final LocalDate FIRST = LocalDate.of(2032, 1, 12);
    private static final LocalDate LAST_OF_EIGHT = FIRST.plusWeeks(7);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());
    private static final RoomId OTHER_ROOM = new RoomId(UUID.randomUUID());
    private static final EventTitle WORD = new EventTitle("Palabra");
    private static final EventContentFields READINGS = new EventContentFields(new Readings("Psalm 1"), null, null,
            null);
    private static final EventContentFields NEW_READINGS = new EventContentFields(new Readings("Psalm 51"), null,
            null, null);

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final FakeCommunityDirectory communities = new FakeCommunityDirectory();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor otherModerator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OTHER);
    private final Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);

    private CreateWordSeriesService creation;
    private EditSeriesTextsService seriesEdition;
    private EditEventService occurrenceEdition;
    private DeleteEventService deletion;

    @BeforeEach
    void setUp() {
        creation = new CreateWordSeriesService(spaces, events, communities, CLOCK);
        useServicesAt(CLOCK);
    }

    private void useServicesAt(Clock clock) {
        seriesEdition = new EditSeriesTextsService(spaces, events, communities, clock);
        occurrenceEdition = new EditEventService(spaces, events, communities, new FakeConvivenceCalendarLock(),
                clock);
        deletion = new DeleteEventService(spaces, events, clock);
    }

    private static EventSchedule slotOn(LocalDate date) {
        return new EventSchedule.SingleDay(date, SLOT);
    }

    private EventDetails createSeries(Actor actor, LocalDate until) {
        return creation.create(actor, null, EventType.WORD, WORD, slotOn(FIRST),
                new EventPlace.RoomPlace(ROOM), READINGS, new WeeklyRecurrence(until));
    }

    private List<Event> storedSeries() {
        return events.stored.values().stream()
                .sorted((left, right) -> left.schedule().start().compareTo(right.schedule().start())).toList();
    }

    private void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    private EditEventCommand command(long version, EventTitle title, EventSchedule schedule, EventPlace place,
            EventContentFields fields) {
        return new EditEventCommand(version, title, schedule, place, fields);
    }

    private static EditSeriesTextsCommand seriesCommand(long version, EventTitle title, EventContentFields fields) {
        return new EditSeriesTextsCommand(version, title, fields, SeriesScheduleClaim.none());
    }

    private static EditSeriesTextsCommand seriesCommand(long version, EventTitle title, EventContentFields fields,
            SeriesScheduleClaim claim) {
        return new EditSeriesTextsCommand(version, title, fields, claim);
    }

    @Test
    void aWeeklyWordCreatesOneEventPerWeekAndASingleSeriesRequest() {
        EventDetails created = createSeries(moderator, LAST_OF_EIGHT);

        List<Event> stored = storedSeries();
        assertThat(stored).hasSize(8);
        assertThat(stored).extracting(event -> event.schedule().firstDate())
                .containsExactlyElementsOf(FIRST.datesUntil(LAST_OF_EIGHT.plusDays(1), Period.ofWeeks(1))
                        .toList());
        assertThat(stored).extracting(Event::id).doesNotHaveDuplicates();
        assertThat(stored).allSatisfy(event -> {
            assertThat(event.type()).isEqualTo(EventType.WORD);
            assertThat(event.communityId()).isEqualTo(OWN);
            assertThat(event.title()).isEqualTo(WORD);
            assertThat(event.place()).isEqualTo(new EventPlace.RoomPlace(ROOM));
        });
        assertThat(stored).extracting(event -> ((WordContent) event.content()).seriesId())
                .doesNotContainNull().containsOnly(((WordContent) stored.getFirst().content()).seriesId());
        assertThat(created.event().id()).isEqualTo(stored.getFirst().id());
        assertThat(spaces.commands).isEmpty();
        assertThat(spaces.seriesCommands).hasSize(1);
    }

    @Test
    void theSeriesRequestCarriesEveryOccurrenceTheSlotTheRoomAndTheHolder() {
        createSeries(moderator, LAST_OF_EIGHT);

        EventSeriesBookingCommand command = spaces.seriesCommands.getFirst();
        assertThat(command.roomId()).isEqualTo(ROOM.value());
        assertThat(command.communityId()).isEqualTo(OWN.value());
        assertThat(command.requestedBy()).isEqualTo(moderator.userId().value());
        assertThat(command.startTime()).isEqualTo(SLOT.start());
        assertThat(command.endTime()).isEqualTo(SLOT.end());
        assertThat(command.recurrenceUntil()).isEqualTo(LAST_OF_EIGHT);
        assertThat(command.occurrences()).extracting(SeriesOccurrence::date).containsExactlyElementsOf(
                storedSeries().stream().map(event -> event.schedule().firstDate()).toList());
        assertThat(command.occurrences()).extracting(SeriesOccurrence::eventId)
                .containsExactlyElementsOf(storedSeries().stream().map(event -> event.id().value()).toList());
    }

    @Test
    void everyOccurrenceKeepsTheSeriesRequestAndItsOwnBooking() {
        createSeries(moderator, LAST_OF_EIGHT);

        List<Event> stored = storedSeries();
        assertThat(stored).allSatisfy(event -> assertThat(event.booking()).containsInstanceOf(
                EventBookingRef.RoomBookingRef.class));
        assertThat(stored).extracting(event -> ((EventBookingRef.RoomBookingRef) event.booking().orElseThrow())
                .bookingRequestId()).containsOnly(new BookingRequestId(spaces.nextBookingRequestId));
        assertThat(stored).extracting(event -> ((EventBookingRef.RoomBookingRef) event.booking().orElseThrow())
                .occurrence()).doesNotContain(Optional.empty()).doesNotHaveDuplicates();
    }

    @Test
    void theDetailsReturnedAreThoseOfTheFirstOccurrenceWithItsPendingRequest() {
        EventDetails created = createSeries(moderator, LAST_OF_EIGHT);

        assertThat(created.event().schedule().firstDate()).isEqualTo(FIRST);
        assertThat(created.booking()).isPresent();
    }

    @Test
    void aConflictOnAnyOccurrenceRejectsTheWholeSeriesListingEveryConflictingDate() {
        spaces.result = new EventBookingResult.Occupied(List.of(
                new EventBookingConflict(FIRST.plusWeeks(2), SLOT.start(), SLOT.end()),
                new EventBookingConflict(FIRST.plusWeeks(5), SLOT.start(), SLOT.end())));

        assertThatThrownBy(() -> createSeries(moderator, LAST_OF_EIGHT)).isInstanceOfSatisfying(RoomOccupied.class,
                failure -> assertThat(failure.conflicts()).extracting(conflict -> conflict.date())
                        .containsExactly(FIRST.plusWeeks(2), FIRST.plusWeeks(5)));
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aRoomThatCannotBeUsedRejectsTheSeries() {
        spaces.result = new EventBookingResult.RoomUnavailable(EventBookingResult.RoomUnavailable.Reason.INACTIVE);
        assertThatThrownBy(() -> createSeries(moderator, LAST_OF_EIGHT)).isInstanceOf(RoomInactive.class);

        spaces.result = new EventBookingResult.RoomUnavailable(EventBookingResult.RoomUnavailable.Reason.NOT_FOUND);
        assertThatThrownBy(() -> createSeries(moderator, LAST_OF_EIGHT)).isInstanceOf(RoomNotFound.class);
        assertThat(events.stored).isEmpty();
    }

    @Test
    void anUntilDateBeforeTheFirstDateIsRejectedBeforeBooking() {
        assertInvalid(() -> createSeries(moderator, FIRST.minusDays(1)), "recurrence.until",
                "RECURRENCE_UNTIL_BEFORE_DATE");
        assertThat(spaces.seriesCommands).isEmpty();
    }

    @Test
    void anUntilDateMoreThanOneYearAfterIsRejectedBeforeBooking() {
        assertInvalid(() -> createSeries(moderator, FIRST.plusYears(1).plusDays(1)), "recurrence.until",
                "RECURRENCE_TOO_LONG");
        assertThat(spaces.seriesCommands).isEmpty();
    }

    @Test
    void aSeriesOfTheLongestAllowedLengthHasFiftyThreeOccurrences() {
        createSeries(moderator, FIRST.plusYears(1));

        assertThat(events.stored).hasSize(53);
        assertThat(spaces.seriesCommands.getFirst().occurrences()).hasSize(53);
    }

    @Test
    void aRecurrenceOnAnyTypeOtherThanWordIsNotAllowed() {
        for (EventType type : List.of(EventType.PASSAGE, EventType.CONVIVENCE, EventType.EUCHARIST)) {
            assertInvalid(() -> creation.create(moderator, null, type, WORD, slotOn(FIRST),
                    new EventPlace.RoomPlace(ROOM), READINGS, new WeeklyRecurrence(LAST_OF_EIGHT)), "recurrence",
                    "RECURRENCE_NOT_ALLOWED");
        }
        assertThat(spaces.seriesCommands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aSeriesWithoutRoomOrWithAVenueIsRejected() {
        assertInvalid(() -> creation.create(moderator, null, EventType.WORD, WORD, slotOn(FIRST),
                new EventPlace.NoPlace(), READINGS, new WeeklyRecurrence(LAST_OF_EIGHT)), "place", "PLACE_REQUIRED");
        assertInvalid(() -> creation.create(moderator, null, EventType.WORD, WORD, slotOn(FIRST),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), null), READINGS,
                new WeeklyRecurrence(LAST_OF_EIGHT)), "place", "PLACE_NOT_ALLOWED");
    }

    @Test
    void aSeriesStartingOnASaturdayIsRejected() {
        assertInvalid(() -> creation.create(moderator, null, EventType.WORD, WORD,
                slotOn(FIRST.plusDays(5)), new EventPlace.RoomPlace(ROOM), READINGS,
                new WeeklyRecurrence(LAST_OF_EIGHT)), "date", "DAY_NOT_ALLOWED");
        assertThat(spaces.seriesCommands).isEmpty();
    }

    @Test
    void aSeriesStartingInThePastIsRejected() {
        assertInvalid(() -> creation.create(moderator, null, EventType.WORD, WORD,
                slotOn(LocalDate.of(2031, 12, 8)), new EventPlace.RoomPlace(ROOM), READINGS,
                new WeeklyRecurrence(LocalDate.of(2032, 1, 12))), "startTime", "START_NOT_IN_FUTURE");
        assertThat(spaces.seriesCommands).isEmpty();
    }

    @Test
    void aRegisteredUserOrAModeratorOfAnotherCommunityCannotCreateASeriesForIt() {
        assertThatThrownBy(() -> createSeries(registered, LAST_OF_EIGHT)).isInstanceOf(AgendaForbidden.class);
        assertThatThrownBy(() -> creation.create(otherModerator, OWN, EventType.WORD, WORD, slotOn(FIRST),
                new EventPlace.RoomPlace(ROOM), READINGS, new WeeklyRecurrence(LAST_OF_EIGHT)))
                .isInstanceOf(AgendaForbidden.class);
        assertThat(spaces.seriesCommands).isEmpty();
    }

    @Test
    void deletingOneOccurrenceCancelsOnlyItsBookingAndLeavesTheRest() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event third = storedSeries().get(2);

        deletion.delete(moderator, third.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).hasSize(7).doesNotContainKey(third.id());
        assertThat(spaces.cancelled).hasSize(1);
        var booking = (EventBookingRef.RoomBookingRef) third.booking().orElseThrow();
        assertThat(spaces.cancelled).containsExactly(
                new io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef(
                        booking.bookingRequestId().value(), booking.occurrence().map(BookingId::value)));
        assertThat(spaces.cancelledSeries).isEmpty();
    }

    @Test
    void deletingTheSeriesRemovesTheFutureOccurrencesAndKeepsTheOnesAlreadyStarted() {
        createSeries(moderator, LAST_OF_EIGHT);
        useServicesAt(AFTER_THREE_OCCURRENCES);
        Event fourth = storedSeries().get(3);
        List<EventId> started = storedSeries().subList(0, 3).stream().map(Event::id).toList();

        deletion.delete(moderator, fourth.id(), EditScope.SERIES);

        assertThat(events.stored.keySet()).containsExactlyInAnyOrderElementsOf(started);
        assertThat(spaces.cancelledSeries).hasSize(1);
        assertThat(spaces.cancelled).isEmpty();
    }

    @Test
    void deletingTheSeriesFromAnOccurrenceKeepsTheEarlierOnesAndCancelsFromItsBooking() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event sixth = storedSeries().get(5);
        List<EventId> earlier = storedSeries().subList(0, 5).stream().map(Event::id).toList();

        deletion.delete(moderator, sixth.id(), EditScope.SERIES);

        assertThat(events.stored.keySet()).containsExactlyInAnyOrderElementsOf(earlier);
        var booking = (EventBookingRef.RoomBookingRef) sixth.booking().orElseThrow();
        assertThat(spaces.cancelledSeries).containsExactly(
                new io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef(
                        booking.bookingRequestId().value(), booking.occurrence().map(BookingId::value)));
    }

    @Test
    void deletingTheSeriesFromAnOccurrenceAlreadyStartedStillRemovesTheFutureOnes() {
        createSeries(moderator, LAST_OF_EIGHT);
        useServicesAt(AFTER_THREE_OCCURRENCES);
        Event startedOne = storedSeries().get(1);

        deletion.delete(moderator, startedOne.id(), EditScope.SERIES);

        assertThat(events.stored).hasSize(3);
        assertThat(spaces.cancelledSeries).hasSize(1);
    }

    @Test
    void aModeratorOfAnotherCommunityCannotDeleteTheSeries() {
        createSeries(moderator, LAST_OF_EIGHT);

        assertThatThrownBy(() -> deletion.delete(otherModerator, storedSeries().getFirst().id(), EditScope.SERIES))
                .isInstanceOf(EventNotFound.class);
        assertThat(events.stored).hasSize(8);
        assertThat(spaces.cancelledSeries).isEmpty();
    }

    @Test
    void editingTheReadingsOfAnOccurrenceLeavesTheOtherOccurrencesAndTheBookingsUntouched() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        occurrenceEdition.edit(moderator, second.id(), command(0, new EventTitle("Penitencial"),
                second.schedule(), second.place(), NEW_READINGS));

        assertThat(readingsOf(events.stored.get(second.id()))).isEqualTo("Psalm 51");
        assertThat(storedSeries()).filteredOn(event -> !event.id().equals(second.id()))
                .allSatisfy(event -> assertThat(readingsOf(event)).isEqualTo("Psalm 1"));
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void editingTheTextsOfTheSeriesChangesThisAndTheLaterOccurrencesButNotTheEarlierOnes() {
        createSeries(moderator, LAST_OF_EIGHT);
        useServicesAt(AFTER_THREE_OCCURRENCES);
        Event fifth = storedSeries().get(4);

        EventDetails edited = seriesEdition.edit(moderator, fifth.id(),
                seriesCommand(0, new EventTitle("Penitencial"), NEW_READINGS));

        List<Event> stored = storedSeries();
        assertThat(edited.event().id()).isEqualTo(fifth.id());
        assertThat(stored.subList(0, 4)).allSatisfy(event -> {
            assertThat(readingsOf(event)).isEqualTo("Psalm 1");
            assertThat(event.title()).isEqualTo(WORD);
        });
        assertThat(stored.subList(4, 8)).allSatisfy(event -> {
            assertThat(readingsOf(event)).isEqualTo("Psalm 51");
            assertThat(event.title()).isEqualTo(new EventTitle("Penitencial"));
        });
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void editingTheTextsOfTheSeriesFromTheFirstOccurrenceChangesAllOfThem() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event first = storedSeries().getFirst();

        seriesEdition.edit(moderator, first.id(), seriesCommand(0, WORD, NEW_READINGS));

        assertThat(storedSeries()).allSatisfy(event -> assertThat(readingsOf(event)).isEqualTo("Psalm 51"));
    }

    @Test
    void changingTheDateOfAnOccurrenceOfASeriesIsLocked() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        assertThatThrownBy(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD, NEW_READINGS,
                new SeriesScheduleClaim(second.schedule().firstDate().plusDays(1), null, null, null))))
                .isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> occurrenceEdition.edit(moderator, second.id(), command(0, WORD,
                slotOn(second.schedule().firstDate().plusDays(1)), second.place(), NEW_READINGS)))
                .isInstanceOf(SeriesScheduleLocked.class);
        assertThat(storedSeries()).allSatisfy(event -> assertThat(readingsOf(event)).isEqualTo("Psalm 1"));
    }

    @Test
    void changingTheSlotOrTheRoomOfTheSeriesIsLocked() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        assertThatThrownBy(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD, NEW_READINGS,
                new SeriesScheduleClaim(null, LocalTime.of(19, 0), null, null))))
                .isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD, NEW_READINGS,
                new SeriesScheduleClaim(null, null, LocalTime.of(21, 0), null))))
                .isInstanceOf(SeriesScheduleLocked.class);
        assertThatThrownBy(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD, NEW_READINGS,
                new SeriesScheduleClaim(null, null, null, new EventPlace.RoomPlace(OTHER_ROOM)))))
                .isInstanceOf(SeriesScheduleLocked.class);
        assertThat(storedSeries()).allSatisfy(event -> assertThat(readingsOf(event)).isEqualTo("Psalm 1"));
    }

    @Test
    void anEditOfTheSeriesWithAnInvalidTitleChangesNothing() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        assertInvalid(() -> seriesEdition.edit(moderator, second.id(),
                seriesCommand(0, new EventTitle("Other"), NEW_READINGS)), "title", "TITLE_NOT_ALLOWED");
        assertThat(storedSeries()).allSatisfy(event -> assertThat(readingsOf(event)).isEqualTo("Psalm 1"));
    }

    @Test
    void anEditOfTheSeriesWithAStaleVersionIsRejected() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        assertThatThrownBy(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(5, WORD, NEW_READINGS)))
                .isInstanceOf(ConcurrentModification.class);
        assertThat(storedSeries()).allSatisfy(event -> assertThat(readingsOf(event)).isEqualTo("Psalm 1"));
    }

    @Test
    void editingTheSeriesWithoutReadingsKeepsTheReadingsOfEveryOccurrence() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        seriesEdition.edit(moderator, second.id(), seriesCommand(0, new EventTitle("Penitencial"),
                new EventContentFields(null, null, null, null)));

        assertThat(storedSeries().subList(0, 1)).allSatisfy(event -> assertThat(event.title()).isEqualTo(WORD));
        assertThat(storedSeries().subList(1, 8)).allSatisfy(event -> {
            assertThat(event.title()).isEqualTo(new EventTitle("Penitencial"));
            assertThat(readingsOf(event)).isEqualTo("Psalm 1");
        });
    }

    @Test
    void aSeriesEditAcceptsTheCurrentDateSlotAndRoomAsTheClaim() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD, NEW_READINGS,
                new SeriesScheduleClaim(second.schedule().firstDate(), SLOT.start(), SLOT.end(),
                        new EventPlace.RoomPlace(ROOM))));

        assertThat(readingsOf(events.stored.get(second.id()))).isEqualTo("Psalm 51");
    }

    @Test
    void aSeriesEditWithDataOfAnotherTypeIsRejected() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        assertInvalid(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD,
                new EventContentFields(null, new ConvivenceBody("Food"), null, null))), "body",
                "FIELD_NOT_ALLOWED");
    }

    @Test
    void aDeactivatedCommunityCannotCreateASeries() {
        communities.inactive.add(OWN);

        assertInvalid(() -> createSeries(moderator, LAST_OF_EIGHT), "communityId", "COMMUNITY_DEACTIVATED");
        assertThat(spaces.seriesCommands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aDeactivatedCommunityCannotEditTheSeriesTexts() {
        createSeries(moderator, LAST_OF_EIGHT);
        communities.inactive.add(OWN);
        Event second = storedSeries().get(1);

        assertInvalid(() -> seriesEdition.edit(moderator, second.id(), seriesCommand(0, WORD, NEW_READINGS)),
                "communityId", "COMMUNITY_DEACTIVATED");
    }

    @Test
    void aModeratorOfAnotherCommunityCannotEditTheSeries() {
        createSeries(moderator, LAST_OF_EIGHT);
        Event second = storedSeries().get(1);

        assertThatThrownBy(() -> seriesEdition.edit(otherModerator, second.id(),
                seriesCommand(0, WORD, NEW_READINGS))).isInstanceOf(EventNotFound.class);
    }

    @Test
    void editingTheSeriesOfAnEventThatBelongsToNoSeriesIsNotAllowed() {
        Event single = events.save(Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, OWN, WORD,
                slotOn(FIRST), new EventPlace.RoomPlace(ROOM), new WordContent(new Readings("Psalm 1"),
                        null), new EventBookingRef.RoomBookingRef(new BookingRequestId(UUID.randomUUID()),
                        Optional.empty()), moderator.userId(), Instant.parse("2031-12-01T08:30:00Z"), 0L));

        assertInvalid(() -> seriesEdition.edit(moderator, single.id(), seriesCommand(0, WORD, NEW_READINGS)),
                "scope", "RECURRENCE_NOT_ALLOWED");
    }

    @Test
    void deletingTheSeriesOfAnEventThatBelongsToNoSeriesIsNotAllowed() {
        Event single = events.save(Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, OWN, WORD,
                slotOn(FIRST), new EventPlace.RoomPlace(ROOM), new WordContent(new Readings("Psalm 1"),
                        null), new EventBookingRef.RoomBookingRef(new BookingRequestId(UUID.randomUUID()),
                        Optional.empty()), moderator.userId(), Instant.parse("2031-12-01T08:30:00Z"), 0L));

        assertInvalid(() -> deletion.delete(moderator, single.id(), EditScope.SERIES), "scope",
                "RECURRENCE_NOT_ALLOWED");
        assertThat(events.stored).containsKey(single.id());
        assertThat(spaces.cancelledSeries).isEmpty();
    }

    private static String readingsOf(Event event) {
        return ((WordContent) event.content()).readings().value();
    }
}
