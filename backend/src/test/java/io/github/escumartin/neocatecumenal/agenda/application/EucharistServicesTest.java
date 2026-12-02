package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.service.CreateEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.DeleteEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditEventService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EucharistServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));
    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
    private static final CommunityId C = new CommunityId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());
    private static final VenueId RESTAURANT = new VenueId(UUID.randomUUID());
    private static final EventTitle TITLE = new EventTitle("Eucharist");

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final FakeCommunityDirectory communities = new FakeCommunityDirectory();
    private final FakeConvivenceCalendarLock calendarLock = new FakeConvivenceCalendarLock();
    private final Actor moderatorA = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, A);
    private final Actor moderatorB = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, B);
    private final Actor moderatorC = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, C);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, A);

    private CreateEventService creation;
    private EditEventService edition;
    private DeleteEventService deletion;

    @BeforeEach
    void setUp() {
        communities.numbers.put(A, 1);
        communities.numbers.put(B, 2);
        communities.numbers.put(C, 3);
        spaces.venueKinds.put(RESTAURANT.value(), PlaceKind.RESTAURANT);
        creation = new CreateEventService(spaces, events, communities, calendarLock, CLOCK);
        edition = new EditEventService(spaces, events, communities, calendarLock, CLOCK);
        deletion = new DeleteEventService(spaces, events, CLOCK);
    }

    private static EventContentFields fields(CommunityId holder, CommunityId... participants) {
        return new EventContentFields(null, null, null, Set.of(participants), holder);
    }

    private EventDetails create(Actor actor, CommunityId acting, EventPlace place, EventContentFields content) {
        return creation.create(actor, acting, EventType.EUCHARIST, TITLE, new EventSchedule.SingleDay(SATURDAY, SLOT),
                place, content);
    }

    private EventDetails createWithRoom(Actor actor, CommunityId acting, EventContentFields content) {
        return create(actor, acting, new EventPlace.RoomPlace(ROOM), content);
    }

    private EditEventCommand edit(EventPlace place, EventContentFields content) {
        return new EditEventCommand(0, TITLE, new EventSchedule.SingleDay(SATURDAY, SLOT), place, content);
    }

    private static io.github.escumartin.neocatecumenal.spaces.EventBookingRef roomRef(Event event) {
        var room = (EventBookingRef.RoomBookingRef) event.booking().orElseThrow();
        return new io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef(
                room.bookingRequestId().value(), Optional.empty());
    }

    private void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void aModeratorCreatesAnEucharistHeldByTheirOwnCommunity() {
        EventDetails created = createWithRoom(moderatorA, null, fields(null, A, B));

        assertThat(created.event().communityId()).isEqualTo(A);
        assertThat(((EucharistContent) created.event().content()).participants()).containsExactlyInAnyOrder(A, B);
        assertThat(spaces.commands).hasSize(1);
        assertThat(spaces.commands.getFirst().communityId()).isEqualTo(A.value());
        assertThat(created.booking()).isPresent();
    }

    @Test
    void anAdministratorChoosesTheHolderOfTheRoomBooking() {
        EventDetails created = createWithRoom(administrator, A, fields(B, A, B, C));

        assertThat(created.event().communityId()).isEqualTo(B);
        assertThat(spaces.commands.getFirst().communityId()).isEqualTo(B.value());
    }

    @Test
    void anAdministratorWithoutAChosenHolderUsesTheCommunityTheyActFor() {
        EventDetails created = createWithRoom(administrator, C, fields(null, A, C));

        assertThat(created.event().communityId()).isEqualTo(C);
    }

    @Test
    void aHolderOutsideTheParticipantsIsRejectedAndNothingIsBooked() {
        assertInvalid(() -> createWithRoom(administrator, A, fields(C, A, B)), "bookingCommunityId",
                "HOLDER_NOT_PARTICIPANT");
        assertThat(spaces.commands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void anEucharistWithoutPlaceIsHeldByTheParticipantWithTheLowestNumber() {
        EventDetails created = create(moderatorC, null, new EventPlace.NoPlace(), fields(null, C, B));

        assertThat(created.event().communityId()).isEqualTo(B);
        assertThat(created.event().booking()).isEmpty();
        assertThat(spaces.commands).isEmpty();
        assertThat(spaces.venueCommands).isEmpty();
    }

    @Test
    void aModeratorMustIncludeTheirOwnCommunity() {
        assertInvalid(() -> createWithRoom(moderatorA, null, fields(null, B, C)), "participantCommunityIds",
                "OWN_COMMUNITY_REQUIRED");
        assertThat(events.stored).isEmpty();
    }

    @Test
    void anEucharistWithoutParticipantsIsRejected() {
        assertInvalid(() -> createWithRoom(administrator, A, new EventContentFields(null, null, null, null, null)),
                "participantCommunityIds", "PARTICIPANTS_REQUIRED");
    }

    @Test
    void theActingCommunityAndTheParticipantsAreLockedInOneAscendingPass() {
        CommunityId low = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        CommunityId middle = new CommunityId(UUID.fromString("80000000-0000-0000-0000-000000000001"));
        CommunityId high = new CommunityId(UUID.fromString("ffffffff-0000-0000-0000-000000000001"));
        Actor moderatorHigh = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, high);

        createWithRoom(moderatorHigh, null, fields(null, high, low, middle));

        assertThat(communities.locked).containsExactly(low, middle, high);
    }

    @Test
    void anUnknownParticipantIsRejected() {
        communities.missing.add(C);

        assertInvalid(() -> createWithRoom(administrator, A, fields(null, A, C)), "participantCommunityIds",
                "COMMUNITY_NOT_FOUND");
        assertThat(spaces.commands).isEmpty();
    }

    @Test
    void aDeactivatedParticipantIsRejected() {
        communities.inactive.add(C);

        assertInvalid(() -> createWithRoom(administrator, A, fields(null, A, C)), "participantCommunityIds",
                "COMMUNITY_DEACTIVATED");
    }

    @Test
    void anEucharistHeldInARestaurantBooksTheVenueForItsDay() {
        EventDetails created = create(moderatorA, null, new EventPlace.VenuePlace(RESTAURANT, null),
                fields(null, A, B));

        assertThat(spaces.venueCommands).hasSize(1);
        var command = spaces.venueCommands.getFirst();
        assertThat(command.venueId()).isEqualTo(RESTAURANT.value());
        assertThat(command.communityId()).isEqualTo(A.value());
        assertThat(command.firstDate()).isEqualTo(SATURDAY);
        assertThat(command.startsAt()).isEqualTo(SATURDAY.atTime(SLOT.start()));
        assertThat(command.lastDate()).isEqualTo(SATURDAY);
        assertThat(command.allowedKinds()).containsExactlyInAnyOrder(PlaceKind.HOTEL, PlaceKind.RESTAURANT);
        assertThat(created.event().place()).isEqualTo(new EventPlace.VenuePlace(RESTAURANT, VenueKind.RESTAURANT));
        assertThat(created.event().booking()).containsInstanceOf(EventBookingRef.VenueBookingRef.class);
        assertThat(created.booking()).hasValueSatisfying(info -> assertThat(info.status().name())
                .isEqualTo("CONFIRMED"));
    }

    @Test
    void creatingAnEventInAVenueLooksTheVenueKindUpOnce() {
        create(moderatorA, null, new EventPlace.VenuePlace(RESTAURANT, null), fields(null, A, B));

        assertThat(spaces.venueKindLookups).isEqualTo(1);
    }

    @Test
    void anUnknownVenueIsRejectedAsNotFound() {
        assertThatThrownBy(() -> create(moderatorA, null,
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), null), fields(null, A)))
                .isInstanceOf(io.github.escumartin.neocatecumenal.agenda.domain.VenueNotFound.class);
        assertThat(events.stored).isEmpty();
    }

    private Event stored(EventContentFields content) {
        EventDetails created = createWithRoom(administrator, A, content);
        return events.stored.get(created.event().id());
    }

    @Test
    void removingTheHolderTransfersTheBookingToTheLowestNumberedRemainingParticipant() {
        Event eucharist = stored(fields(A, A, C, B));

        EventDetails edited = edition.edit(administrator, eucharist.id(),
                edit(new EventPlace.RoomPlace(ROOM), fields(null, C, B)));

        assertThat(edited.event().communityId()).isEqualTo(B);
        assertThat(spaces.transfers).containsExactly(new FakeSpaces.Transfer(
                roomRef(eucharist), B.value()));
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void theBookingIsTransferredEvenWhenItWasRejected() {
        Event eucharist = stored(fields(A, A, B));
        var request = ((EventBookingRef.RoomBookingRef) eucharist.booking().orElseThrow()).bookingRequestId();
        spaces.reject(request.value(), "Room closed");

        edition.edit(administrator, eucharist.id(), edit(new EventPlace.RoomPlace(ROOM), fields(null, B)));

        assertThat(spaces.transfers).hasSize(1);
        assertThat(spaces.transfers.getFirst().community()).isEqualTo(B.value());
    }

    @Test
    void aBookingThatAlreadyStartedAbortsTheHolderChangeAsAnEventAlreadyStarted() {
        Event eucharist = stored(fields(A, A, B));
        spaces.transferOutcome = TransferOutcome.ALREADY_STARTED;

        assertThatThrownBy(() -> edition.edit(administrator, eucharist.id(),
                edit(new EventPlace.RoomPlace(ROOM), fields(null, B))))
                .isInstanceOf(io.github.escumartin.neocatecumenal.agenda.domain.EventAlreadyStarted.class);
    }

    @Test
    void addingCommunitiesKeepsTheHolderAndTheBooking() {
        Event eucharist = stored(fields(A, A, B));

        EventDetails edited = edition.edit(moderatorA, eucharist.id(),
                edit(new EventPlace.RoomPlace(ROOM), fields(null, A, B, C)));

        assertThat(edited.event().communityId()).isEqualTo(A);
        assertThat(((EucharistContent) edited.event().content()).participants())
                .containsExactlyInAnyOrder(A, B, C);
        assertThat(spaces.transfers).isEmpty();
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void aModeratorCannotRemoveTheirOwnCommunity() {
        Event eucharist = stored(fields(A, A, B));

        assertInvalid(() -> edition.edit(moderatorA, eucharist.id(),
                edit(new EventPlace.RoomPlace(ROOM), fields(null, B))),
                "participantCommunityIds", "OWN_COMMUNITY_REQUIRED");
        assertThat(spaces.transfers).isEmpty();
    }

    @Test
    void anEditWithoutParticipantsIsRejected() {
        Event eucharist = stored(fields(A, A, B));

        assertInvalid(() -> edition.edit(administrator, eucharist.id(), edit(new EventPlace.RoomPlace(ROOM),
                new EventContentFields(null, null, null, null))), "participantCommunityIds",
                "PARTICIPANTS_REQUIRED");
    }

    @Test
    void aNewlyAddedUnknownCommunityIsRejected() {
        Event eucharist = stored(fields(A, A, B));
        communities.missing.add(C);

        assertInvalid(() -> edition.edit(administrator, eucharist.id(),
                edit(new EventPlace.RoomPlace(ROOM), fields(null, A, B, C))),
                "participantCommunityIds", "COMMUNITY_NOT_FOUND");
    }

    @Test
    void aModeratorOfAParticipantCommunityEditsAnEucharistHeldByAnother() {
        Event eucharist = stored(fields(A, A, B));
        var command = new EditEventCommand(0, new EventTitle("Eucharist of the youth"),
                new EventSchedule.SingleDay(SATURDAY, SLOT), new EventPlace.RoomPlace(ROOM), fields(null, A, B));

        EventDetails edited = edition.edit(moderatorB, eucharist.id(), command);

        assertThat(edited.event().title()).isEqualTo(new EventTitle("Eucharist of the youth"));
        assertThat(edited.canManage()).isTrue();
    }

    @Test
    void aModeratorOfAnUninvolvedCommunityDoesNotSeeTheEucharist() {
        Event eucharist = stored(fields(A, A, B));

        assertThatThrownBy(() -> edition.edit(moderatorC, eucharist.id(),
                edit(new EventPlace.RoomPlace(ROOM), fields(null, A, B))))
                .isInstanceOf(EventNotFound.class);
        assertThatThrownBy(() -> deletion.delete(moderatorC, eucharist.id(), EditScope.OCCURRENCE))
                .isInstanceOf(EventNotFound.class);
    }

    @Test
    void aModeratorOfAParticipantCommunityDeletesTheEucharistAndCancelsItsBooking() {
        Event eucharist = stored(fields(A, A, B));

        deletion.delete(moderatorB, eucharist.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).isEmpty();
        assertThat(spaces.cancelled).containsExactly(roomRef(eucharist));
    }

    @Test
    void movingAnEucharistFromARoomToARestaurantReplacesItsBooking() {
        Event eucharist = stored(fields(A, A, B));

        EventDetails edited = edition.edit(administrator, eucharist.id(),
                edit(new EventPlace.VenuePlace(RESTAURANT, null), fields(null, A, B)));

        assertThat(spaces.replacements).hasSize(1);
        assertThat(spaces.replacements.getFirst().next()).containsInstanceOf(
                io.github.escumartin.neocatecumenal.spaces.EventPlacement.VenueDays.class);
        assertThat(edited.event().place()).isEqualTo(new EventPlace.VenuePlace(RESTAURANT, VenueKind.RESTAURANT));
        assertThat(edited.booking()).hasValueSatisfying(info -> assertThat(info.status())
                .isEqualTo(io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus.CONFIRMED));
    }
}
