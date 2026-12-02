package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditEventService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventAlreadyStarted;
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
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EditWordServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final LocalDate MONDAY = LocalDate.of(2030, 5, 13);
    private static final LocalDate TUESDAY = LocalDate.of(2030, 5, 14);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor otherModerator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OTHER);
    private final Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, OTHER);

    private final FakeCommunityDirectory communities = new FakeCommunityDirectory();

    private EditEventService service;
    private Event word;
    private BookingRequestId originalRequest;

    @BeforeEach
    void setUp() {
        service = new EditEventService(spaces, events, communities, new FakeConvivenceCalendarLock(), CLOCK);
        word = storedWord(MONDAY);
    }

    private Event storedWord(LocalDate date) {
        originalRequest = new BookingRequestId(UUID.randomUUID());
        spaces.book(originalRequest.value(), EventBookingState.PENDING);
        return events.save(Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, OWN,
                new EventTitle("Palabra"), new EventSchedule.SingleDay(date, SLOT), new EventPlace.RoomPlace(ROOM),
                new WordContent(new Readings("Psalm 1"), null),
                new EventBookingRef.RoomBookingRef(originalRequest, Optional.empty()), moderator.userId(),
                Instant.parse("2030-05-01T08:30:00Z"), 0L));
    }

    private EditEventCommand command(long version, String title, LocalDate date, TimeSlot slot, RoomId room,
            String readings) {
        return new EditEventCommand(version, new EventTitle(title), new EventSchedule.SingleDay(date, slot),
                new EventPlace.RoomPlace(room), new EventContentFields(new Readings(readings), null, null, null));
    }

    private EventDetails edit(Actor actor, EditEventCommand command) {
        return service.edit(actor, word.id(), command);
    }

    private Event reloaded() {
        return events.findById(word.id()).orElseThrow();
    }

    @Test
    void editingOnlyTheTextsKeepsTheBooking() {
        EventDetails edited = edit(moderator, command(0, "Penitencial", MONDAY, SLOT, ROOM, "Psalm 51"));

        assertThat(spaces.replacements).isEmpty();
        assertThat(spaces.cancelled).isEmpty();
        assertThat(reloaded().title()).isEqualTo(new EventTitle("Penitencial"));
        assertThat(reloaded().content()).isEqualTo(new WordContent(new Readings("Psalm 51"), null));
        assertThat(reloaded().booking()).contains(new EventBookingRef.RoomBookingRef(originalRequest,
                Optional.empty()));
        assertThat(edited.booking()).hasValueSatisfying(info -> assertThat(info.status().name()).isEqualTo("PENDING"));
        assertThat(edited.canManage()).isTrue();
    }

    @Test
    void changingTheDateReplacesTheBookingWithANewPendingOne() {
        EventDetails edited = edit(moderator, command(0, "Palabra", TUESDAY, SLOT, ROOM, "Psalm 1"));

        assertThat(spaces.replacements).hasSize(1);
        var replacement = spaces.replacements.getFirst();
        assertThat(replacement.eventId()).isEqualTo(word.id().value());
        assertThat(replacement.current()).contains(new io.github.escumartin.neocatecumenal.spaces.EventBookingRef
                .RoomBookingRef(originalRequest.value(), Optional.empty()));
        assertThat(replacement.next()).contains(new EventPlacement.RoomSlot(ROOM.value(), TUESDAY, SLOT.start(),
                SLOT.end()));
        assertThat(replacement.communityId()).isEqualTo(OWN.value());
        assertThat(replacement.changedBy()).isEqualTo(moderator.userId().value());
        assertThat(spaces.views.get(originalRequest.value()).state()).isEqualTo(EventBookingState.CANCELLED);
        assertThat(reloaded().schedule()).isEqualTo(new EventSchedule.SingleDay(TUESDAY, SLOT));
        assertThat(reloaded().booking().orElseThrow()).isNotEqualTo(new EventBookingRef.RoomBookingRef(
                originalRequest, Optional.empty()));
        assertThat(edited.booking()).hasValueSatisfying(info -> assertThat(info.status().name()).isEqualTo("PENDING"));
    }

    @Test
    void changingTheSlotReplacesTheBooking() {
        TimeSlot later = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));

        edit(moderator, command(0, "Palabra", MONDAY, later, ROOM, "Psalm 1"));

        assertThat(spaces.replacements).hasSize(1);
        assertThat(spaces.replacements.getFirst().next()).contains(new EventPlacement.RoomSlot(ROOM.value(), MONDAY,
                later.start(), later.end()));
    }

    @Test
    void changingTheRoomReplacesTheBooking() {
        RoomId otherRoom = new RoomId(UUID.randomUUID());

        edit(moderator, command(0, "Palabra", MONDAY, SLOT, otherRoom, "Psalm 1"));

        assertThat(spaces.replacements).hasSize(1);
        assertThat(spaces.replacements.getFirst().next()).contains(new EventPlacement.RoomSlot(otherRoom.value(),
                MONDAY, SLOT.start(), SLOT.end()));
    }

    @Test
    void aConflictLeavesTheEventAndItsBookingUntouched() {
        spaces.replaceResult = new ReplaceResult.Occupied(List.of(
                new EventBookingConflict(TUESDAY, LocalTime.of(17, 0), LocalTime.of(19, 0))));

        assertThatThrownBy(() -> edit(moderator, command(0, "Penitencial", TUESDAY, SLOT, ROOM, "Psalm 51")))
                .isInstanceOfSatisfying(RoomOccupied.class, failure -> {
                    assertThat(failure.conflicts()).hasSize(1);
                    assertThat(failure.conflicts().getFirst().date()).isEqualTo(TUESDAY);
                    assertThat(failure.conflicts().getFirst().slot())
                            .isEqualTo(new TimeSlot(LocalTime.of(17, 0), LocalTime.of(19, 0)));
                });
        assertThat(reloaded().title()).isEqualTo(new EventTitle("Palabra"));
        assertThat(reloaded().schedule()).isEqualTo(new EventSchedule.SingleDay(MONDAY, SLOT));
        assertThat(reloaded().booking()).contains(new EventBookingRef.RoomBookingRef(originalRequest,
                Optional.empty()));
    }

    @Test
    void aBookingThatAlreadyStartedAbortsTheEditAsAnEventAlreadyStarted() {
        spaces.replaceResult = new ReplaceResult.AlreadyStarted();

        assertThatThrownBy(() -> edit(moderator, command(0, "Palabra", TUESDAY, SLOT, ROOM, "Psalm 1")))
                .isInstanceOf(EventAlreadyStarted.class);
        assertThat(reloaded().schedule()).isEqualTo(new EventSchedule.SingleDay(MONDAY, SLOT));
    }

    @Test
    void aWordOfADeactivatedCommunityCannotBeEdited() {
        communities.inactive.add(OWN);

        assertThatThrownBy(() -> edit(moderator, command(0, "Penitencial", MONDAY, SLOT, ROOM, "Psalm 51")))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_DEACTIVATED");
                });
        assertThat(reloaded().title()).isEqualTo(new EventTitle("Palabra"));
    }

    @Test
    void anInactiveNewRoomIsRejected() {
        spaces.replaceResult = new ReplaceResult.RoomUnavailable(EventBookingResult.RoomUnavailable.Reason.INACTIVE);

        assertThatThrownBy(() -> edit(moderator, command(0, "Palabra", TUESDAY, SLOT, ROOM, "Psalm 1")))
                .isInstanceOf(RoomInactive.class);
    }

    @Test
    void anUnknownNewRoomIsRejected() {
        spaces.replaceResult = new ReplaceResult.RoomUnavailable(EventBookingResult.RoomUnavailable.Reason.NOT_FOUND);

        assertThatThrownBy(() -> edit(moderator, command(0, "Palabra", TUESDAY, SLOT, ROOM, "Psalm 1")))
                .isInstanceOf(RoomNotFound.class);
    }

    @Test
    void anEventThatAlreadyStartedCannotBeEdited() {
        word = storedWord(LocalDate.of(2030, 5, 10));
        events.save(Event.restore(word.id(), EventType.WORD, OWN, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(LocalDate.of(2030, 5, 10),
                        new TimeSlot(LocalTime.of(9, 0), LocalTime.of(10, 0))),
                new EventPlace.RoomPlace(ROOM), new WordContent(new Readings("Psalm 1"), null),
                word.booking().orElse(null), moderator.userId(), word.createdAt(), 0L));

        assertThatThrownBy(() -> edit(moderator, command(0, "Palabra", TUESDAY, SLOT, ROOM, "Psalm 1")))
                .isInstanceOf(EventAlreadyStarted.class);
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void aStaleVersionIsAConcurrentModificationAndChangesNothing() {
        assertThatThrownBy(() -> edit(moderator, command(3, "Penitencial", TUESDAY, SLOT, ROOM, "Psalm 51")))
                .isInstanceOf(ConcurrentModification.class);
        assertThat(spaces.replacements).isEmpty();
        assertThat(reloaded().title()).isEqualTo(new EventTitle("Palabra"));
    }

    @Test
    void aLegacyWordOnASaturdayCannotBeSavedWithoutMovingItToAWeekday() {
        word = storedWord(SATURDAY);

        assertThatThrownBy(() -> edit(moderator, command(0, "Palabra", SATURDAY, SLOT, ROOM, "Psalm 51")))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("date");
                    assertThat(failure.code()).isEqualTo("DAY_NOT_ALLOWED");
                });
        assertThat(reloaded().content()).isEqualTo(new WordContent(new Readings("Psalm 1"), null));
    }

    @Test
    void aLegacyWordOnASaturdayCanBeMovedToAWeekdayReplacingItsBooking() {
        word = storedWord(SATURDAY);

        edit(moderator, command(0, "Palabra", TUESDAY, SLOT, ROOM, "Psalm 1"));

        assertThat(spaces.replacements).hasSize(1);
        assertThat(reloaded().schedule()).isEqualTo(new EventSchedule.SingleDay(TUESDAY, SLOT));
    }

    @Test
    void aTitleOtherThanTheAcceptedOnesIsRejected() {
        assertThatThrownBy(() -> edit(moderator, command(0, "Misa", MONDAY, SLOT, ROOM, "Psalm 1")))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("TITLE_NOT_ALLOWED"));
    }

    @Test
    void movingTheWordToAPastDayIsRejected() {
        assertThatThrownBy(() -> edit(moderator,
                command(0, "Palabra", LocalDate.of(2030, 5, 7), SLOT, ROOM, "Psalm 1")))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("START_NOT_IN_FUTURE"));
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void aModeratorOfAnotherCommunityGetsNotFound() {
        assertThatThrownBy(() -> edit(otherModerator, command(0, "Palabra", MONDAY, SLOT, ROOM, "Psalm 2")))
                .isInstanceOf(EventNotFound.class);
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void aRegisteredUserOfTheCommunityIsForbidden() {
        assertThatThrownBy(() -> edit(registered, command(0, "Palabra", MONDAY, SLOT, ROOM, "Psalm 2")))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void anAdministratorEditsAnyCommunityEvent() {
        edit(administrator, command(0, "Penitencial", MONDAY, SLOT, ROOM, "Psalm 51"));

        assertThat(reloaded().title()).isEqualTo(new EventTitle("Penitencial"));
    }

    @Test
    void anUnknownEventIsNotFound() {
        assertThatThrownBy(() -> service.edit(administrator, new EventId(UUID.randomUUID()),
                command(0, "Palabra", MONDAY, SLOT, ROOM, "Psalm 1")))
                .isInstanceOf(EventNotFound.class);
    }
}
