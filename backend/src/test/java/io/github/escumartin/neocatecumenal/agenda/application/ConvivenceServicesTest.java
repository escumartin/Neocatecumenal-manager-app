package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.service.CreateEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditEventService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceContent;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceMonthTaken;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Price;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueKind;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConvivenceServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2031-12-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final LocalDate SUNDAY_IN_JANUARY = LocalDate.of(2032, 1, 11);
    private static final LocalDate LATER_SUNDAY_IN_JANUARY = LocalDate.of(2032, 1, 25);
    private static final LocalDate SUNDAY_IN_FEBRUARY = LocalDate.of(2032, 2, 8);
    private static final EventSchedule WEEKEND_ACROSS_MONTHS = new EventSchedule.FullDays(LocalDate.of(2032, 1, 31),
            LocalDate.of(2032, 2, 1));
    private static final EventSchedule WEEKEND_IN_FEBRUARY = new EventSchedule.FullDays(LocalDate.of(2032, 2, 14),
            LocalDate.of(2032, 2, 15));
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(10, 0), LocalTime.of(18, 0));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());
    private static final VenueId HOTEL = new VenueId(UUID.randomUUID());
    private static final VenueId RESTAURANT = new VenueId(UUID.randomUUID());
    private static final EventTitle TITLE = new EventTitle("Convivence");
    private static final EventContentFields CONTENT = new EventContentFields(null, new ConvivenceBody("Bring food"),
            new Price(new BigDecimal("15.00")), null);

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final FakeCommunityDirectory communities = new FakeCommunityDirectory();
    private final FakeConvivenceCalendarLock calendarLock = new FakeConvivenceCalendarLock();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor otherModerator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OTHER);

    private CreateEventService creation;
    private EditEventService edition;

    @BeforeEach
    void setUp() {
        spaces.venueKinds.put(HOTEL.value(), PlaceKind.HOTEL);
        spaces.venueKinds.put(RESTAURANT.value(), PlaceKind.RESTAURANT);
        creation = new CreateEventService(spaces, events, communities, calendarLock, CLOCK);
        edition = new EditEventService(spaces, events, communities, calendarLock, CLOCK);
    }

    private static EventSchedule sunday(LocalDate date) {
        return new EventSchedule.SingleDay(date, SLOT);
    }

    private EventDetails create(Actor actor, EventSchedule schedule, EventPlace place) {
        return creation.create(actor, null, EventType.CONVIVENCE, TITLE, schedule, place, CONTENT);
    }

    private EventDetails edit(Actor actor, Event event, EventSchedule schedule, EventPlace place,
            EventContentFields content) {
        return edition.edit(actor, event.id(), new EditEventCommand(0, TITLE, schedule, place, content));
    }

    private Event createdOn(LocalDate date) {
        return events.stored.get(create(moderator, sunday(date), new EventPlace.NoPlace()).event().id());
    }

    private void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void aOneDayConvivenceWithoutPlaceIsSavedWithItsBodyAndPrice() {
        EventDetails created = create(moderator, sunday(SUNDAY_IN_JANUARY), new EventPlace.NoPlace());

        Event saved = events.stored.get(created.event().id());
        assertThat(saved.content()).isEqualTo(ConvivenceContent.of(new ConvivenceBody("Bring food"),
                new Price(new BigDecimal("15.00"))));
        assertThat(saved.booking()).isEmpty();
        assertThat(spaces.commands).isEmpty();
        assertThat(spaces.venueCommands).isEmpty();
    }

    @Test
    void aSecondConvivenceOfTheSameCommunityInTheMonthIsRejectedWithTheExistingOne() {
        Event first = createdOn(SUNDAY_IN_JANUARY);

        assertThatThrownBy(() -> create(moderator, sunday(LATER_SUNDAY_IN_JANUARY), new EventPlace.NoPlace()))
                .isInstanceOfSatisfying(ConvivenceMonthTaken.class,
                        failure -> assertThat(failure.existingEventId()).isEqualTo(first.id()));
        assertThat(events.stored).hasSize(1);
    }

    @Test
    void aWeekendStartingOnTheLastDayOfJanuaryCountsInJanuary() {
        Event weekend = events.stored.get(create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.VenuePlace(HOTEL,
                null)).event().id());

        assertThatThrownBy(() -> create(moderator, sunday(SUNDAY_IN_JANUARY), new EventPlace.NoPlace()))
                .isInstanceOfSatisfying(ConvivenceMonthTaken.class,
                        failure -> assertThat(failure.existingEventId()).isEqualTo(weekend.id()));
        assertThat(create(moderator, sunday(SUNDAY_IN_FEBRUARY), new EventPlace.NoPlace()).event()).isNotNull();
    }

    @Test
    void anotherCommunityMayHaveItsOwnConvivenceInTheSameMonth() {
        createdOn(SUNDAY_IN_JANUARY);

        EventDetails created = create(otherModerator, sunday(SUNDAY_IN_JANUARY), new EventPlace.NoPlace());

        assertThat(created.event().communityId()).isEqualTo(OTHER);
    }

    @Test
    void theMonthOfTheCommunityIsLockedBeforeCheckingIt() {
        createdOn(SUNDAY_IN_JANUARY);

        assertThat(calendarLock.locks).containsExactly(new FakeConvivenceCalendarLock.Lock(OWN,
                YearMonth.of(2032, 1)));
    }

    @Test
    void aOneDayConvivenceInARoomUsesTheRoomBookingFlow() {
        EventDetails created = create(moderator, sunday(SUNDAY_IN_JANUARY), new EventPlace.RoomPlace(ROOM));

        assertThat(spaces.commands).hasSize(1);
        assertThat(spaces.commands.getFirst().roomId()).isEqualTo(ROOM.value());
        assertThat(spaces.commands.getFirst().date()).isEqualTo(SUNDAY_IN_JANUARY);
        assertThat(spaces.venueCommands).isEmpty();
        assertThat(created.booking()).hasValueSatisfying(info -> assertThat(info.status())
                .isEqualTo(EventBookingStatus.PENDING));
    }

    @Test
    void aWeekendConvivenceInARoomIsRejectedBeforeBookingAnything() {
        assertInvalid(() -> create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.RoomPlace(ROOM)), "place",
                "PLACE_NOT_ALLOWED");
        assertThat(spaces.commands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aWeekendConvivenceWithoutPlaceIsRejected() {
        assertInvalid(() -> create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.NoPlace()), "place",
                "PLACE_REQUIRED");
    }

    @Test
    void aWeekendConvivenceInAHotelBooksTheWholeWeekend() {
        EventDetails created = create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.VenuePlace(HOTEL, null));

        var command = spaces.venueCommands.getFirst();
        assertThat(command.venueId()).isEqualTo(HOTEL.value());
        assertThat(command.communityId()).isEqualTo(OWN.value());
        assertThat(command.firstDate()).isEqualTo(LocalDate.of(2032, 1, 31));
        assertThat(command.lastDate()).isEqualTo(LocalDate.of(2032, 2, 1));
        assertThat(command.allowedKinds()).containsExactlyInAnyOrder(PlaceKind.HOTEL, PlaceKind.RESTAURANT);
        assertThat(created.event().place()).isEqualTo(new EventPlace.VenuePlace(HOTEL, VenueKind.HOTEL));
        assertThat(created.event().booking()).containsInstanceOf(EventBookingRef.VenueBookingRef.class);
        assertThat(created.booking()).hasValueSatisfying(info -> assertThat(info.status())
                .isEqualTo(EventBookingStatus.CONFIRMED));
    }

    @Test
    void aOneDayConvivenceInARestaurantBooksThatSingleDay() {
        create(moderator, sunday(SUNDAY_IN_JANUARY), new EventPlace.VenuePlace(RESTAURANT, null));

        var command = spaces.venueCommands.getFirst();
        assertThat(command.firstDate()).isEqualTo(SUNDAY_IN_JANUARY);
        assertThat(command.lastDate()).isEqualTo(SUNDAY_IN_JANUARY);
    }

    @Test
    void aVenueOccupiedOnTheDaysRejectsTheCreationWithThoseDays() {
        List<LocalDate> days = List.of(LocalDate.of(2032, 1, 31));
        spaces.venueResult = new VenueBookingResult.VenueOccupied(days);

        assertThatThrownBy(() -> create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.VenuePlace(HOTEL, null)))
                .isInstanceOfSatisfying(VenueOccupied.class,
                        failure -> assertThat(failure.dates()).isEqualTo(days));
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aVenueThatIsNotUsableRejectsTheCreation() {
        spaces.venueResult = new VenueBookingResult.VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason
                .INACTIVE);
        assertThatThrownBy(() -> create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.VenuePlace(HOTEL, null)))
                .isInstanceOf(VenueInactive.class);

        spaces.venueResult = new VenueBookingResult.VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason
                .NOT_FOUND);
        assertThatThrownBy(() -> create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.VenuePlace(HOTEL, null)))
                .isInstanceOf(VenueNotFound.class);

        spaces.venueResult = new VenueBookingResult.VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason
                .KIND_NOT_ALLOWED);
        assertInvalid(() -> create(moderator, WEEKEND_ACROSS_MONTHS, new EventPlace.VenuePlace(HOTEL, null)),
                "place", "PLACE_NOT_ALLOWED");
        assertThat(events.stored).isEmpty();
    }

    @Test
    void editingTheTextsOfTheOnlyConvivenceOfTheMonthIsNotBlockedByItself() {
        Event convivence = createdOn(SUNDAY_IN_JANUARY);
        EventContentFields changed = new EventContentFields(null, new ConvivenceBody("Bring drinks"),
                new Price(new BigDecimal("20.00")), null);

        EventDetails edited = edit(moderator, convivence, sunday(SUNDAY_IN_JANUARY), new EventPlace.NoPlace(),
                changed);

        assertThat(((ConvivenceContent) edited.event().content()).price().euros())
                .isEqualByComparingTo("20.00");
        assertThat(spaces.replacements).isEmpty();
    }

    @Test
    void movingAConvivenceIntoAMonthThatAlreadyHasOneIsRejectedWithTheExistingOne() {
        Event inJanuary = createdOn(SUNDAY_IN_JANUARY);
        Event inFebruary = createdOn(SUNDAY_IN_FEBRUARY);

        assertThatThrownBy(() -> edit(moderator, inFebruary, sunday(LATER_SUNDAY_IN_JANUARY),
                new EventPlace.NoPlace(), CONTENT)).isInstanceOfSatisfying(ConvivenceMonthTaken.class,
                        failure -> assertThat(failure.existingEventId()).isEqualTo(inJanuary.id()));
    }

    @Test
    void theNewMonthIsLockedWhenAConvivenceIsEdited() {
        Event inJanuary = createdOn(SUNDAY_IN_JANUARY);
        calendarLock.locks.clear();

        edit(moderator, inJanuary, sunday(SUNDAY_IN_FEBRUARY), new EventPlace.NoPlace(), CONTENT);

        assertThat(calendarLock.locks).containsExactly(new FakeConvivenceCalendarLock.Lock(OWN,
                YearMonth.of(2032, 2)));
    }

    @Test
    void movingAWeekendToAnotherWeekendReplacesTheVenueBookingWithTheNewDays() {
        Event weekend = events.stored.get(create(moderator, WEEKEND_ACROSS_MONTHS,
                new EventPlace.VenuePlace(HOTEL, null)).event().id());

        EventDetails edited = edit(moderator, weekend, WEEKEND_IN_FEBRUARY, new EventPlace.VenuePlace(HOTEL, null),
                CONTENT);

        assertThat(spaces.replacements).hasSize(1);
        assertThat(spaces.replacements.getFirst().current()).isPresent();
        assertThat(spaces.replacements.getFirst().next()).contains(new EventPlacement.VenueDays(HOTEL.value(),
                java.util.Set.of(PlaceKind.HOTEL, PlaceKind.RESTAURANT), LocalDate.of(2032, 2, 14).atStartOfDay(),
                LocalDate.of(2032, 2, 15)));
        assertThat(edited.event().schedule()).isEqualTo(WEEKEND_IN_FEBRUARY);
    }

    @Test
    void movingAWeekendToDaysTakenInTheVenueLeavesTheEventUntouched() {
        Event weekend = events.stored.get(create(moderator, WEEKEND_ACROSS_MONTHS,
                new EventPlace.VenuePlace(HOTEL, null)).event().id());
        List<LocalDate> days = List.of(LocalDate.of(2032, 2, 14));
        spaces.replaceResult = new ReplaceResult.VenueOccupied(days);

        assertThatThrownBy(() -> edit(moderator, weekend, WEEKEND_IN_FEBRUARY, new EventPlace.VenuePlace(HOTEL,
                null), CONTENT)).isInstanceOfSatisfying(VenueOccupied.class,
                        failure -> assertThat(failure.dates()).isEqualTo(days));
        assertThat(events.stored.get(weekend.id()).schedule()).isEqualTo(WEEKEND_ACROSS_MONTHS);
    }

    @Test
    void anEditToAVenueThatIsNotUsableIsRejected() {
        Event weekend = events.stored.get(create(moderator, WEEKEND_ACROSS_MONTHS,
                new EventPlace.VenuePlace(HOTEL, null)).event().id());

        spaces.replaceResult = new ReplaceResult.VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason
                .INACTIVE);
        assertThatThrownBy(() -> edit(moderator, weekend, WEEKEND_IN_FEBRUARY, new EventPlace.VenuePlace(HOTEL,
                null), CONTENT)).isInstanceOf(VenueInactive.class);

        spaces.replaceResult = new ReplaceResult.VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason
                .NOT_FOUND);
        assertThatThrownBy(() -> edit(moderator, weekend, WEEKEND_IN_FEBRUARY, new EventPlace.VenuePlace(HOTEL,
                null), CONTENT)).isInstanceOf(VenueNotFound.class);

        spaces.replaceResult = new ReplaceResult.VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason
                .KIND_NOT_ALLOWED);
        assertInvalid(() -> edit(moderator, weekend, WEEKEND_IN_FEBRUARY, new EventPlace.VenuePlace(HOTEL, null),
                CONTENT), "place", "PLACE_NOT_ALLOWED");
        assertThat(events.stored.get(weekend.id()).schedule()).isEqualTo(WEEKEND_ACROSS_MONTHS);
    }

    @Test
    void takingTheVenueAwayFromAOneDayConvivenceReleasesItsBooking() {
        Event oneDay = events.stored.get(create(moderator, sunday(SUNDAY_IN_JANUARY),
                new EventPlace.VenuePlace(RESTAURANT, null)).event().id());

        EventDetails edited = edit(moderator, oneDay, sunday(SUNDAY_IN_JANUARY), new EventPlace.NoPlace(), CONTENT);

        assertThat(spaces.replacements.getFirst().next()).isEmpty();
        assertThat(edited.event().booking()).isEmpty();
        assertThat(edited.event().place()).isEqualTo(new EventPlace.NoPlace());
    }
}
