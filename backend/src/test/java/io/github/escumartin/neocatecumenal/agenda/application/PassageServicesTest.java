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
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.PassageContent;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueKind;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PassageServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2031-12-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final EventSchedule FRIDAY_TO_SUNDAY = new EventSchedule.FullDays(LocalDate.of(2032, 1, 30),
            LocalDate.of(2032, 2, 1));
    private static final EventSchedule SATURDAY_TO_SUNDAY = new EventSchedule.FullDays(LocalDate.of(2032, 1, 31),
            LocalDate.of(2032, 2, 1));
    private static final EventSchedule NEXT_SATURDAY_TO_SUNDAY = new EventSchedule.FullDays(
            LocalDate.of(2032, 2, 7), LocalDate.of(2032, 2, 8));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final VenueId HOTEL = new VenueId(UUID.randomUUID());
    private static final VenueId OTHER_HOTEL = new VenueId(UUID.randomUUID());
    private static final VenueId RESTAURANT = new VenueId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());
    private static final EventTitle TITLE = new EventTitle("Passage");
    private static final EventContentFields NO_FIELDS = new EventContentFields(null, null, null, null);

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final FakeCommunityDirectory communities = new FakeCommunityDirectory();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor otherModerator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OTHER);
    private final Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);

    private CreateEventService creation;
    private EditEventService edition;
    private DeleteEventService deletion;

    @BeforeEach
    void setUp() {
        spaces.venueKinds.put(HOTEL.value(), PlaceKind.HOTEL);
        spaces.venueKinds.put(OTHER_HOTEL.value(), PlaceKind.HOTEL);
        spaces.venueKinds.put(RESTAURANT.value(), PlaceKind.RESTAURANT);
        FakeConvivenceCalendarLock calendarLock = new FakeConvivenceCalendarLock();
        creation = new CreateEventService(spaces, events, communities, calendarLock, CLOCK);
        edition = new EditEventService(spaces, events, communities, calendarLock, CLOCK);
        deletion = new DeleteEventService(spaces, events, CLOCK);
    }

    private EventDetails create(Actor actor, EventSchedule schedule, EventPlace place) {
        return creation.create(actor, null, EventType.PASSAGE, TITLE, schedule, place, NO_FIELDS);
    }

    private EventDetails edit(Actor actor, Event event, EventSchedule schedule, EventPlace place) {
        return edition.edit(actor, event.id(), new EditEventCommand(0, TITLE, schedule, place, NO_FIELDS));
    }

    private Event passageIn(EventSchedule schedule, VenueId hotel) {
        return events.stored.get(create(moderator, schedule, new EventPlace.VenuePlace(hotel, null)).event().id());
    }

    private void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void aPassageInAHotelBooksTheWholeWeekendConfirmedWithoutApproval() {
        EventDetails created = create(moderator, SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL, null));

        var command = spaces.venueCommands.getFirst();
        assertThat(command.venueId()).isEqualTo(HOTEL.value());
        assertThat(command.communityId()).isEqualTo(OWN.value());
        assertThat(command.firstDate()).isEqualTo(LocalDate.of(2032, 1, 31));
        assertThat(command.startsAt()).isEqualTo(LocalDate.of(2032, 1, 31).atStartOfDay());
        assertThat(command.lastDate()).isEqualTo(LocalDate.of(2032, 2, 1));
        assertThat(command.allowedKinds()).containsExactly(PlaceKind.HOTEL);
        assertThat(created.event().type()).isEqualTo(EventType.PASSAGE);
        assertThat(created.event().content()).isEqualTo(new PassageContent());
        assertThat(created.event().place()).isEqualTo(new EventPlace.VenuePlace(HOTEL, VenueKind.HOTEL));
        assertThat(created.event().booking()).containsInstanceOf(EventBookingRef.VenueBookingRef.class);
        assertThat(created.booking()).hasValueSatisfying(info -> assertThat(info.status())
                .isEqualTo(EventBookingStatus.CONFIRMED));
        assertThat(spaces.commands).isEmpty();
    }

    @Test
    void aPassageMayStartOnAFridayAndEndOnTheFollowingSunday() {
        EventDetails created = create(moderator, FRIDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL, null));

        assertThat(created.event().schedule()).isEqualTo(FRIDAY_TO_SUNDAY);
        assertThat(spaces.venueCommands.getFirst().firstDate()).isEqualTo(LocalDate.of(2032, 1, 30));
    }

    @Test
    void aPassageThatStartsOnAnotherDayIsRejectedBeforeBooking() {
        EventSchedule thursdayToSunday = new EventSchedule.FullDays(LocalDate.of(2032, 1, 29),
                LocalDate.of(2032, 2, 1));

        assertInvalid(() -> create(moderator, thursdayToSunday, new EventPlace.VenuePlace(HOTEL, null)),
                "date", "DAY_NOT_ALLOWED");
        assertThat(spaces.venueCommands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aPassageThatDoesNotEndOnTheFollowingSundayIsRejected() {
        EventSchedule saturdayToMonday = new EventSchedule.FullDays(LocalDate.of(2032, 1, 31),
                LocalDate.of(2032, 2, 2));

        assertInvalid(() -> create(moderator, saturdayToMonday, new EventPlace.VenuePlace(HOTEL, null)),
                "endDate", "DAY_NOT_ALLOWED");
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aPassageWithoutPlaceIsRejected() {
        assertInvalid(() -> create(moderator, SATURDAY_TO_SUNDAY, new EventPlace.NoPlace()), "place",
                "PLACE_REQUIRED");
        assertThat(spaces.venueCommands).isEmpty();
    }

    @Test
    void aPassageInARoomIsRejected() {
        assertInvalid(() -> create(moderator, SATURDAY_TO_SUNDAY, new EventPlace.RoomPlace(ROOM)), "place",
                "PLACE_NOT_ALLOWED");
        assertThat(spaces.commands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aPassageInARestaurantIsRejected() {
        assertInvalid(() -> create(moderator, SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(RESTAURANT, null)),
                "place", "PLACE_NOT_ALLOWED");
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aSingleDayPassageIsRejected() {
        EventSchedule singleDay = new EventSchedule.SingleDay(LocalDate.of(2032, 1, 31),
                new TimeSlot(LocalTime.of(10, 0), LocalTime.of(12, 0)));

        assertInvalid(() -> create(moderator, singleDay, new EventPlace.VenuePlace(HOTEL, null)), "startTime",
                "FIELD_NOT_ALLOWED");
    }

    @Test
    void aHotelOccupiedOnSomeDaysRejectsThePassageWithThoseDaysAndSavesNothing() {
        List<LocalDate> days = List.of(LocalDate.of(2032, 1, 31), LocalDate.of(2032, 2, 1));
        spaces.venueResult = new VenueBookingResult.VenueOccupied(days);

        assertThatThrownBy(() -> create(moderator, SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL, null)))
                .isInstanceOfSatisfying(VenueOccupied.class, failure -> assertThat(failure.dates()).isEqualTo(days));
        assertThat(events.stored).isEmpty();
    }

    @Test
    void anInactiveHotelRejectsThePassage() {
        spaces.venueResult = new VenueBookingResult.VenueUnavailable(
                VenueBookingResult.VenueUnavailable.Reason.INACTIVE);

        assertThatThrownBy(() -> create(moderator, SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL, null)))
                .isInstanceOf(VenueInactive.class);
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aRegisteredUserCannotCreateAPassage() {
        assertThatThrownBy(() -> create(registered, SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL, null)))
                .isInstanceOf(AgendaForbidden.class);
        assertThat(spaces.venueCommands).isEmpty();
    }

    @Test
    void movingAPassageToAnotherWeekendReplacesItsHotelBooking() {
        Event passage = passageIn(SATURDAY_TO_SUNDAY, HOTEL);

        EventDetails edited = edit(moderator, passage, NEXT_SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL,
                null));

        assertThat(spaces.replacements).hasSize(1);
        assertThat(spaces.replacements.getFirst().current()).isPresent();
        assertThat(edited.event().schedule()).isEqualTo(NEXT_SATURDAY_TO_SUNDAY);
        assertThat(edited.event().booking()).containsInstanceOf(EventBookingRef.VenueBookingRef.class);
    }

    @Test
    void changingTheHotelOfAPassageReplacesItsBooking() {
        Event passage = passageIn(SATURDAY_TO_SUNDAY, HOTEL);

        EventDetails edited = edit(moderator, passage, SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(OTHER_HOTEL,
                null));

        assertThat(spaces.replacements).hasSize(1);
        assertThat(edited.event().place()).isEqualTo(new EventPlace.VenuePlace(OTHER_HOTEL, VenueKind.HOTEL));
    }

    @Test
    void takingTheHotelAwayFromAPassageIsRejectedAndKeepsItsBooking() {
        Event passage = passageIn(SATURDAY_TO_SUNDAY, HOTEL);

        assertInvalid(() -> edit(moderator, passage, SATURDAY_TO_SUNDAY, new EventPlace.NoPlace()), "place",
                "PLACE_REQUIRED");
        assertThat(spaces.replacements).isEmpty();
        assertThat(events.stored.get(passage.id()).place()).isEqualTo(new EventPlace.VenuePlace(HOTEL,
                VenueKind.HOTEL));
    }

    @Test
    void movingAPassageToDaysTakenLeavesTheEventUntouched() {
        Event passage = passageIn(SATURDAY_TO_SUNDAY, HOTEL);
        spaces.replaceResult = new ReplaceResult.VenueOccupied(
                List.of(LocalDate.of(2032, 2, 7)));

        assertThatThrownBy(() -> edit(moderator, passage, NEXT_SATURDAY_TO_SUNDAY, new EventPlace.VenuePlace(HOTEL,
                null))).isInstanceOf(VenueOccupied.class);
        assertThat(events.stored.get(passage.id()).schedule()).isEqualTo(SATURDAY_TO_SUNDAY);
    }

    @Test
    void deletingAPassageCancelsItsHotelBookingAndRemovesTheEvent() {
        Event passage = passageIn(SATURDAY_TO_SUNDAY, HOTEL);

        deletion.delete(moderator, passage.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).doesNotContainKey(passage.id());
        assertThat(spaces.cancelled).hasSize(1);
        assertThat(spaces.cancelled.getFirst())
                .isInstanceOf(io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef.class);
    }

    @Test
    void aModeratorOfAnotherCommunityCannotSeeOrDeleteAPassage() {
        Event passage = passageIn(SATURDAY_TO_SUNDAY, HOTEL);

        assertThatThrownBy(() -> deletion.delete(otherModerator, passage.id(), EditScope.OCCURRENCE))
                .isInstanceOf(EventNotFound.class);
        assertThat(events.stored).containsKey(passage.id());
        assertThat(spaces.cancelled).isEmpty();
    }
}
