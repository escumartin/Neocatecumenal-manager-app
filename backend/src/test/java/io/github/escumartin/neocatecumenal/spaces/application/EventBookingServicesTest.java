package io.github.escumartin.neocatecumenal.spaces.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Booked;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Occupied;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.RoomUnavailable;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import io.github.escumartin.neocatecumenal.spaces.EventBookingView;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement.RoomSlot;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement.VenueDays;
import io.github.escumartin.neocatecumenal.spaces.EventSeriesBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.ReplaceEventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.SeriesOccurrence;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueBooked;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueUnavailable;
import io.github.escumartin.neocatecumenal.spaces.application.RoomServicesTest.InMemoryRooms;
import io.github.escumartin.neocatecumenal.spaces.application.service.BookVenueForEventService;
import io.github.escumartin.neocatecumenal.spaces.application.service.CancelEventBookingService;
import io.github.escumartin.neocatecumenal.spaces.application.service.GetEventBookingsService;
import io.github.escumartin.neocatecumenal.spaces.application.service.ReplaceEventBookingService;
import io.github.escumartin.neocatecumenal.spaces.application.service.RequestForEventService;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import io.github.escumartin.neocatecumenal.spaces.application.service.TransferEventBookingService;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.ActorRole;
import io.github.escumartin.neocatecumenal.spaces.domain.Booking;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequest;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.Reason;
import io.github.escumartin.neocatecumenal.spaces.domain.RejectionReason;
import io.github.escumartin.neocatecumenal.spaces.domain.Room;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomId;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomName;
import io.github.escumartin.neocatecumenal.spaces.domain.StatusChange;
import io.github.escumartin.neocatecumenal.spaces.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventBookingServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final LocalDate TODAY = LocalDate.of(2030, 5, 10);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2030, 5, 19);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(20, 30));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final UserId CREATOR = new UserId(UUID.randomUUID());
    private static final Actor ADMIN = new Actor(CREATOR, ActorRole.ADMINISTRATOR, OWN);
    private static final Set<PlaceKind> HOTELS = Set.of(PlaceKind.HOTEL);
    private static final Set<PlaceKind> HOTELS_AND_RESTAURANTS = Set.of(PlaceKind.HOTEL, PlaceKind.RESTAURANT);

    private final InMemoryRooms rooms = new InMemoryRooms();
    private final InMemoryBookingRequests requests = new InMemoryBookingRequests();
    private final InMemoryVenues venues = new InMemoryVenues();
    private final InMemoryVenueBookings venueBookings = new InMemoryVenueBookings();

    private RequestForEventService requestForEvent;
    private BookVenueForEventService bookVenue;
    private CancelEventBookingService cancel;
    private TransferEventBookingService transfer;
    private GetEventBookingsService get;
    private ReplaceEventBookingService replace;
    private Room room;
    private Venue hotel;
    private Venue restaurant;

    @BeforeEach
    void setUp() {
        requestForEvent = new RequestForEventService(rooms, requests, CLOCK);
        bookVenue = new BookVenueForEventService(venues, venueBookings, CLOCK);
        cancel = new CancelEventBookingService(requests, venueBookings, CLOCK);
        transfer = new TransferEventBookingService(requests, venueBookings, CLOCK);
        get = new GetEventBookingsService(rooms, requests, venues, venueBookings);
        replace = new ReplaceEventBookingService(rooms, requests, venues, venueBookings, cancel, requestForEvent,
                bookVenue);
        room = rooms.save(Room.create(ADMIN, new RoomName("Main hall")));
        hotel = venues.save(Venue.create(ADMIN, VenueKind.HOTEL, new VenueName("Sea view")));
        restaurant = venues.save(Venue.create(ADMIN, VenueKind.RESTAURANT, new VenueName("Old mill")));
    }

    private VenueBookingCommand venueCommand(UUID eventId, Venue venue, Set<PlaceKind> allowed, LocalDate first,
            LocalDate last) {
        return new VenueBookingCommand(eventId, venue.id().value(), allowed, OWN.value(), first.atStartOfDay(),
                last);
    }

    private RoomSlot roomSlot(LocalDate date, LocalTime start, LocalTime end) {
        return new RoomSlot(room.id().value(), date, start, end);
    }

    private ReplaceEventBookingCommand replaceCommand(UUID eventId, Optional<EventBookingRef> current,
            Optional<io.github.escumartin.neocatecumenal.spaces.EventPlacement> next) {
        return new ReplaceEventBookingCommand(eventId, current, next, OWN.value(), CREATOR.value(), "Opening word");
    }

    private VenueBooking storedVenueBooking(Venue venue, UUID eventId, LocalDate first, LocalDate last,
            VenueBookingStatus status) {
        return storedVenueBooking(venue, eventId, first.atStartOfDay(), last, status);
    }

    private VenueBooking storedVenueBooking(Venue venue, UUID eventId, LocalDateTime startsAt, LocalDate last,
            VenueBookingStatus status) {
        return venueBookings.save(VenueBooking.restore(new VenueBookingId(UUID.randomUUID()), venue.id(), OWN,
                new EventId(eventId), startsAt, last, status));
    }

    private BookingRequest storedRequest(UUID eventId, LocalDate date, BookingRequestStatus status) {
        Booking booking = new Booking(new BookingId(UUID.randomUUID()), date, SLOT, BookingStatus.valueOf(status.name()));
        return requests.save(BookingRequest.restore(new BookingRequestId(UUID.randomUUID()), room.id(), OWN, CREATOR,
                new Reason("Opening word"), status == BookingRequestStatus.REJECTED ? new RejectionReason("Not now") : null,
                date, date, SLOT, null, new EventId(eventId), status, List.of(booking),
                List.of(new StatusChange(null, null, BookingRequestStatus.PENDING, CREATOR, Instant.parse("2030-05-01T08:00:00Z")))));
    }

    @Test
    void aFreeVenueIsConfirmedForTheEventWithoutApproval() {
        UUID event = UUID.randomUUID();

        VenueBookingResult result = bookVenue.bookVenue(venueCommand(event, hotel, HOTELS, SATURDAY, SUNDAY));

        assertThat(result).isInstanceOf(VenueBooked.class);
        VenueBooking stored = venueBookings.stored.get(new VenueBookingId(((VenueBooked) result).venueBookingId()));
        assertThat(stored.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
        assertThat(stored.eventId()).isEqualTo(new EventId(event));
        assertThat(stored.communityId()).isEqualTo(OWN);
        assertThat(stored.firstDate()).isEqualTo(SATURDAY);
        assertThat(stored.lastDate()).isEqualTo(SUNDAY);
        assertThat(venues.lockedForBooking).containsExactly(hotel.id());
    }

    @Test
    void anUnknownVenueIsUnavailable() {
        Venue unknown = Venue.restore(new io.github.escumartin.neocatecumenal.spaces.domain.VenueId(UUID.randomUUID()),
                VenueKind.HOTEL, new VenueName("Ghost"), true);

        assertThat(bookVenue.bookVenue(venueCommand(UUID.randomUUID(), unknown, HOTELS, SATURDAY, SUNDAY)))
                .isEqualTo(new VenueUnavailable(VenueUnavailable.Reason.NOT_FOUND));
    }

    @Test
    void anInactiveVenueIsUnavailable() {
        venues.save(Venue.restore(hotel.id(), VenueKind.HOTEL, hotel.name(), false));

        assertThat(bookVenue.bookVenue(venueCommand(UUID.randomUUID(), hotel, HOTELS, SATURDAY, SUNDAY)))
                .isEqualTo(new VenueUnavailable(VenueUnavailable.Reason.INACTIVE));
        assertThat(venueBookings.stored).isEmpty();
    }

    @Test
    void aVenueOfAKindTheEventDoesNotAllowIsUnavailable() {
        assertThat(bookVenue.bookVenue(venueCommand(UUID.randomUUID(), restaurant, HOTELS, SATURDAY, SUNDAY)))
                .isEqualTo(new VenueUnavailable(VenueUnavailable.Reason.KIND_NOT_ALLOWED));
        assertThat(venueBookings.stored).isEmpty();
    }

    @Test
    void aRestaurantIsAcceptedWhenTheEventAllowsIt() {
        assertThat(bookVenue.bookVenue(venueCommand(UUID.randomUUID(), restaurant, HOTELS_AND_RESTAURANTS, SATURDAY,
                SATURDAY))).isInstanceOf(VenueBooked.class);
    }

    @Test
    void occupiedDaysAreReportedAndNothingIsSaved() {
        storedVenueBooking(hotel, UUID.randomUUID(), SUNDAY, SUNDAY.plusDays(1), VenueBookingStatus.CONFIRMED);
        int before = venueBookings.stored.size();

        VenueBookingResult result = bookVenue.bookVenue(venueCommand(UUID.randomUUID(), hotel, HOTELS, SATURDAY,
                SUNDAY));

        assertThat(result).isEqualTo(new VenueOccupied(List.of(SUNDAY)));
        assertThat(venueBookings.stored).hasSize(before);
    }

    @Test
    void aCancelledBookingDoesNotOccupyTheVenue() {
        storedVenueBooking(hotel, UUID.randomUUID(), SATURDAY, SUNDAY, VenueBookingStatus.CANCELLED);

        assertThat(bookVenue.bookVenue(venueCommand(UUID.randomUUID(), hotel, HOTELS, SATURDAY, SUNDAY)))
                .isInstanceOf(VenueBooked.class);
    }

    @Test
    void transferringARoomRequestChangesItsHolderInAnyStatus() {
        for (BookingRequestStatus status : BookingRequestStatus.values()) {
            BookingRequest request = storedRequest(UUID.randomUUID(), SATURDAY, status);

            TransferOutcome outcome = transfer.transfer(
                    new RoomBookingRef(request.id().value(), Optional.empty()), OTHER.value());

            assertThat(outcome).isEqualTo(TransferOutcome.TRANSFERRED);
            assertThat(requests.stored.get(request.id()).communityId()).isEqualTo(OTHER);
            assertThat(requests.stored.get(request.id()).status()).isEqualTo(status);
        }
    }

    @Test
    void transferringARoomRequestThatHasStartedIsRejected() {
        UUID eventId = UUID.randomUUID();
        Booking started = new Booking(new BookingId(UUID.randomUUID()), TODAY,
                new TimeSlot(LocalTime.of(9, 0), LocalTime.of(10, 0)), BookingStatus.APPROVED);
        BookingRequest request = requests.save(BookingRequest.restore(new BookingRequestId(UUID.randomUUID()),
                room.id(), OWN, CREATOR, new Reason("Opening word"), null, TODAY, TODAY, started.slot(),
                BookingRequestStatus.APPROVED, List.of(started), List.of()));

        TransferOutcome outcome = transfer.transfer(new RoomBookingRef(request.id().value(), Optional.empty()),
                OTHER.value());

        assertThat(outcome).isEqualTo(TransferOutcome.ALREADY_STARTED);
        assertThat(requests.stored.get(request.id()).communityId()).isEqualTo(OWN);
    }

    @Test
    void transferringAVenueBookingWhoseEventStartsLaterTodayChangesItsHolder() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), TODAY.atTime(20, 0), TODAY,
                VenueBookingStatus.CONFIRMED);

        transfer.transfer(new VenueBookingRef(booking.id().value()), OTHER.value());

        assertThat(venueBookings.stored.get(booking.id()).communityId()).isEqualTo(OTHER);
    }

    @Test
    void transferringAVenueBookingWhoseEventHasStartedIsRejected() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), TODAY.atTime(9, 0), TODAY,
                VenueBookingStatus.CONFIRMED);

        TransferOutcome outcome = transfer.transfer(new VenueBookingRef(booking.id().value()), OTHER.value());

        assertThat(outcome).isEqualTo(TransferOutcome.ALREADY_STARTED);
        assertThat(venueBookings.stored.get(booking.id()).communityId()).isEqualTo(OWN);
    }

    @Test
    void transferringAVenueBookingChangesItsHolderEvenWhenCancelled() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), SATURDAY, SUNDAY,
                VenueBookingStatus.CANCELLED);

        transfer.transfer(new VenueBookingRef(booking.id().value()), OTHER.value());

        assertThat(venueBookings.stored.get(booking.id()).communityId()).isEqualTo(OTHER);
        assertThat(venueBookings.stored.get(booking.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void cancellingAnActiveRoomRequestCancelsIt() {
        BookingRequest request = storedRequest(UUID.randomUUID(), SATURDAY, BookingRequestStatus.APPROVED);

        CancelOutcome outcome = cancel.cancel(new RoomBookingRef(request.id().value(), Optional.empty()),
                CREATOR.value());

        assertThat(outcome).isEqualTo(CancelOutcome.CANCELLED);
        assertThat(requests.stored.get(request.id()).status()).isEqualTo(BookingRequestStatus.CANCELLED);
    }

    @Test
    void cancellingARoomRequestThatHasStartedIsReported() {
        BookingRequest request = storedRequest(UUID.randomUUID(), TODAY, BookingRequestStatus.APPROVED);
        Booking started = new Booking(new BookingId(UUID.randomUUID()), TODAY,
                new TimeSlot(LocalTime.of(9, 0), LocalTime.of(10, 0)), BookingStatus.APPROVED);
        requests.save(BookingRequest.restore(request.id(), room.id(), OWN, CREATOR, new Reason("Opening word"), null,
                TODAY, TODAY, started.slot(), BookingRequestStatus.APPROVED, List.of(started), List.of()));

        CancelOutcome outcome = cancel.cancel(new RoomBookingRef(request.id().value(), Optional.empty()),
                CREATOR.value());

        assertThat(outcome).isEqualTo(CancelOutcome.ALREADY_STARTED);
        assertThat(requests.stored.get(request.id()).status()).isEqualTo(BookingRequestStatus.APPROVED);
    }

    @Test
    void cancellingAnAlreadyCancelledRoomRequestIsNotActive() {
        BookingRequest request = storedRequest(UUID.randomUUID(), SATURDAY, BookingRequestStatus.CANCELLED);

        assertThat(cancel.cancel(new RoomBookingRef(request.id().value(), Optional.empty()), CREATOR.value()))
                .isEqualTo(CancelOutcome.NOT_ACTIVE);
    }

    @Test
    void cancellingAnUnknownRoomRequestIsNotActive() {
        assertThat(cancel.cancel(new RoomBookingRef(UUID.randomUUID(), Optional.empty()), CREATOR.value()))
                .isEqualTo(CancelOutcome.NOT_ACTIVE);
    }

    @Test
    void cancellingAnOccurrenceOfASeriesLeavesTheOthers() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        EventBookingResult booked = requestForEvent.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.id().value(), OWN.value(), CREATOR.value(),
                List.of(new SeriesOccurrence(first, SATURDAY), new SeriesOccurrence(second, SATURDAY.plusWeeks(1))),
                SLOT.start(), SLOT.end(), SATURDAY.plusWeeks(1), "Weekly word"));
        Booked series = (Booked) booked;

        CancelOutcome outcome = cancel.cancel(new RoomBookingRef(series.bookingRequestId(),
                Optional.of(series.bookingIdsByEvent().get(first))), CREATOR.value());

        assertThat(outcome).isEqualTo(CancelOutcome.CANCELLED);
        BookingRequest stored = requests.stored.get(new BookingRequestId(series.bookingRequestId()));
        assertThat(stored.bookings()).extracting(Booking::status)
                .containsExactly(BookingStatus.CANCELLED, BookingStatus.PENDING);
        assertThat(stored.status()).isEqualTo(BookingRequestStatus.PENDING);
    }

    @Test
    void cancellingTheWholeSeriesCancelsEveryOccurrenceNotStarted() {
        EventBookingResult booked = requestForEvent.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.id().value(), OWN.value(), CREATOR.value(),
                List.of(new SeriesOccurrence(UUID.randomUUID(), SATURDAY),
                        new SeriesOccurrence(UUID.randomUUID(), SATURDAY.plusWeeks(1))),
                SLOT.start(), SLOT.end(), SATURDAY.plusWeeks(1), "Weekly word"));
        UUID request = ((Booked) booked).bookingRequestId();

        CancelOutcome outcome = cancel.cancelSeries(new RoomBookingRef(request, Optional.empty()), CREATOR.value());

        assertThat(outcome).isEqualTo(CancelOutcome.CANCELLED);
        assertThat(requests.stored.get(new BookingRequestId(request)).status())
                .isEqualTo(BookingRequestStatus.CANCELLED);
    }

    @Test
    void cancellingTheSeriesFromAnOccurrenceKeepsTheEarlierOnes() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        Booked series = (Booked) requestForEvent.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.id().value(), OWN.value(), CREATOR.value(),
                List.of(new SeriesOccurrence(first, SATURDAY), new SeriesOccurrence(second, SATURDAY.plusWeeks(1)),
                        new SeriesOccurrence(third, SATURDAY.plusWeeks(2))),
                SLOT.start(), SLOT.end(), SATURDAY.plusWeeks(2), "Weekly word"));

        CancelOutcome outcome = cancel.cancelSeries(new RoomBookingRef(series.bookingRequestId(),
                Optional.of(series.bookingIdsByEvent().get(second))), CREATOR.value());

        assertThat(outcome).isEqualTo(CancelOutcome.CANCELLED);
        BookingRequest stored = requests.stored.get(new BookingRequestId(series.bookingRequestId()));
        assertThat(stored.bookings()).extracting(Booking::status).containsExactly(BookingStatus.PENDING,
                BookingStatus.CANCELLED, BookingStatus.CANCELLED);
        assertThat(stored.status()).isEqualTo(BookingRequestStatus.PENDING);
    }

    @Test
    void cancellingAVenueBookingCancelsIt() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), SATURDAY, SUNDAY,
                VenueBookingStatus.CONFIRMED);

        CancelOutcome outcome = cancel.cancel(new VenueBookingRef(booking.id().value()), CREATOR.value());

        assertThat(outcome).isEqualTo(CancelOutcome.CANCELLED);
        assertThat(venueBookings.stored.get(booking.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void cancellingAVenueBookingThatHasStartedIsReported() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), TODAY, SUNDAY,
                VenueBookingStatus.CONFIRMED);

        assertThat(cancel.cancel(new VenueBookingRef(booking.id().value()), CREATOR.value()))
                .isEqualTo(CancelOutcome.ALREADY_STARTED);
        assertThat(venueBookings.stored.get(booking.id()).status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void cancellingAVenueBookingWhoseEventStartsLaterTodayCancelsIt() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), TODAY.atTime(20, 0), TODAY,
                VenueBookingStatus.CONFIRMED);

        assertThat(cancel.cancel(new VenueBookingRef(booking.id().value()), CREATOR.value()))
                .isEqualTo(CancelOutcome.CANCELLED);
        assertThat(venueBookings.stored.get(booking.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void cancellingAVenueBookingWhoseEventStartedThisMorningIsReported() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), TODAY.atTime(9, 0), TODAY,
                VenueBookingStatus.CONFIRMED);

        assertThat(cancel.cancel(new VenueBookingRef(booking.id().value()), CREATOR.value()))
                .isEqualTo(CancelOutcome.ALREADY_STARTED);
    }

    @Test
    void replacingAVenueBookingWhoseEventStartsLaterTodayMovesIt() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, TODAY.atTime(20, 0), TODAY,
                VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(new VenueDays(restaurant.id().value(), HOTELS_AND_RESTAURANTS, SATURDAY.atTime(20, 0),
                        SATURDAY))));

        assertThat(result).isInstanceOf(ReplaceResult.Replaced.class);
        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void cancellingACancelledOrUnknownVenueBookingIsNotActive() {
        VenueBooking booking = storedVenueBooking(hotel, UUID.randomUUID(), SATURDAY, SUNDAY,
                VenueBookingStatus.CANCELLED);

        assertThat(cancel.cancel(new VenueBookingRef(booking.id().value()), CREATOR.value()))
                .isEqualTo(CancelOutcome.NOT_ACTIVE);
        assertThat(cancel.cancel(new VenueBookingRef(UUID.randomUUID()), CREATOR.value()))
                .isEqualTo(CancelOutcome.NOT_ACTIVE);
    }

    @Test
    void theBookingsOfAPageAreReadInBatchWithTheCurrentPlaceName() {
        BookingRequest approved = storedRequest(UUID.randomUUID(), SATURDAY, BookingRequestStatus.APPROVED);
        BookingRequest rejected = storedRequest(UUID.randomUUID(), SATURDAY, BookingRequestStatus.REJECTED);
        VenueBooking confirmed = storedVenueBooking(hotel, UUID.randomUUID(), SATURDAY, SUNDAY,
                VenueBookingStatus.CONFIRMED);
        venues.save(Venue.restore(hotel.id(), VenueKind.HOTEL, new VenueName("Harbour inn"), false));
        EventBookingRef approvedRef = new RoomBookingRef(approved.id().value(), Optional.empty());
        EventBookingRef rejectedRef = new RoomBookingRef(rejected.id().value(), Optional.empty());
        EventBookingRef venueRef = new VenueBookingRef(confirmed.id().value());

        Map<EventBookingRef, EventBookingView> views = get.get(List.of(approvedRef, rejectedRef, venueRef));

        assertThat(views.get(approvedRef)).isEqualTo(new EventBookingView(EventBookingState.APPROVED,
                Optional.empty(), PlaceKind.ROOM, room.id().value(), "Main hall", OWN.value()));
        assertThat(views.get(rejectedRef).state()).isEqualTo(EventBookingState.REJECTED);
        assertThat(views.get(rejectedRef).rejectionReason()).contains("Not now");
        assertThat(views.get(venueRef)).isEqualTo(new EventBookingView(EventBookingState.CONFIRMED, Optional.empty(),
                PlaceKind.HOTEL, hotel.id().value(), "Harbour inn", OWN.value()));
    }

    @Test
    void theStateOfASeriesOccurrenceIsTheOneOfItsBooking() {
        EventBookingResult booked = requestForEvent.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.id().value(), OWN.value(), CREATOR.value(),
                List.of(new SeriesOccurrence(UUID.randomUUID(), SATURDAY),
                        new SeriesOccurrence(UUID.randomUUID(), SATURDAY.plusWeeks(1))),
                SLOT.start(), SLOT.end(), SATURDAY.plusWeeks(1), "Weekly word"));
        Booked series = (Booked) booked;
        UUID occurrence = series.bookingIdsByEvent().values().iterator().next();
        cancel.cancel(new RoomBookingRef(series.bookingRequestId(), Optional.of(occurrence)), CREATOR.value());
        EventBookingRef ref = new RoomBookingRef(series.bookingRequestId(), Optional.of(occurrence));

        assertThat(get.get(List.of(ref)).get(ref).state()).isEqualTo(EventBookingState.CANCELLED);
    }

    @Test
    void aPurgedBookingIsAbsentFromTheResult() {
        EventBookingRef missingRoom = new RoomBookingRef(UUID.randomUUID(), Optional.empty());
        EventBookingRef missingVenue = new VenueBookingRef(UUID.randomUUID());

        assertThat(get.get(List.of(missingRoom, missingVenue))).isEmpty();
    }

    @Test
    void anEmptyBatchReadsNothing() {
        assertThat(get.get(List.of())).isEmpty();
    }

    @Test
    void aSeriesIsBookedAllOrNothingWithOneBookingPerEvent() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        EventBookingResult result = requestForEvent.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.id().value(), OWN.value(), CREATOR.value(),
                List.of(new SeriesOccurrence(first, SATURDAY), new SeriesOccurrence(second, SATURDAY.plusWeeks(1))),
                SLOT.start(), SLOT.end(), SATURDAY.plusWeeks(1), "Weekly word"));

        assertThat(result).isInstanceOf(Booked.class);
        Booked booked = (Booked) result;
        assertThat(booked.bookingIdsByEvent()).containsOnlyKeys(first, second);
        BookingRequest stored = requests.stored.get(new BookingRequestId(booked.bookingRequestId()));
        assertThat(stored.bookings()).extracting(Booking::eventId)
                .containsExactly(new EventId(first), new EventId(second));
        assertThat(stored.recurrence()).isPresent();
        assertThat(stored.communityId()).isEqualTo(OWN);
    }

    @Test
    void aSeriesWithConflictsReportsEveryConflictingDateAndSavesNothing() {
        BookingRequest blocking = storedRequest(UUID.randomUUID(), SATURDAY, BookingRequestStatus.APPROVED);
        storedRequest(UUID.randomUUID(), SATURDAY.plusWeeks(2), BookingRequestStatus.PENDING);
        int before = requests.stored.size();

        EventBookingResult result = requestForEvent.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.id().value(), OWN.value(), CREATOR.value(),
                List.of(new SeriesOccurrence(UUID.randomUUID(), SATURDAY),
                        new SeriesOccurrence(UUID.randomUUID(), SATURDAY.plusWeeks(1)),
                        new SeriesOccurrence(UUID.randomUUID(), SATURDAY.plusWeeks(2))),
                SLOT.start(), SLOT.end(), SATURDAY.plusWeeks(2), "Weekly word"));

        assertThat(blocking).isNotNull();
        assertThat(result).isEqualTo(new Occupied(List.of(
                new EventBookingConflict(SATURDAY, SLOT.start(), SLOT.end()),
                new EventBookingConflict(SATURDAY.plusWeeks(2), SLOT.start(), SLOT.end()))));
        assertThat(requests.stored).hasSize(before);
    }

    @Test
    void aSeriesOnAnUnknownOrInactiveRoomIsUnavailable() {
        EventSeriesBookingCommand unknown = new EventSeriesBookingCommand(UUID.randomUUID(), OWN.value(),
                CREATOR.value(), List.of(new SeriesOccurrence(UUID.randomUUID(), SATURDAY)), SLOT.start(), SLOT.end(),
                SATURDAY, "Weekly word");
        rooms.save(Room.restore(room.id(), room.name(), false));
        EventSeriesBookingCommand inactive = new EventSeriesBookingCommand(room.id().value(), OWN.value(),
                CREATOR.value(), List.of(new SeriesOccurrence(UUID.randomUUID(), SATURDAY)), SLOT.start(), SLOT.end(),
                SATURDAY, "Weekly word");

        assertThat(requestForEvent.requestSeriesForEvents(unknown))
                .isEqualTo(new RoomUnavailable(RoomUnavailable.Reason.NOT_FOUND));
        assertThat(requestForEvent.requestSeriesForEvents(inactive))
                .isEqualTo(new RoomUnavailable(RoomUnavailable.Reason.INACTIVE));
    }

    @Test
    void aCurrentRoomRequestThatHasStartedAbortsTheReplacementWithoutBookingTheNext() {
        UUID event = UUID.randomUUID();
        Booking started = new Booking(new BookingId(UUID.randomUUID()), TODAY,
                new TimeSlot(LocalTime.of(9, 0), LocalTime.of(10, 0)), BookingStatus.APPROVED);
        BookingRequest current = requests.save(BookingRequest.restore(new BookingRequestId(UUID.randomUUID()),
                room.id(), OWN, CREATOR, new Reason("Opening word"), null, TODAY, TODAY, started.slot(), null,
                new EventId(event), BookingRequestStatus.APPROVED, List.of(started), List.of()));
        int requestsBefore = requests.stored.size();

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new RoomBookingRef(current.id().value(), Optional.empty())),
                Optional.of(roomSlot(SATURDAY, SLOT.start(), SLOT.end()))));

        assertThat(result).isEqualTo(new ReplaceResult.AlreadyStarted());
        assertThat(requests.stored).hasSize(requestsBefore);
        assertThat(requests.stored.get(current.id()).status()).isEqualTo(BookingRequestStatus.APPROVED);
    }

    @Test
    void aCurrentVenueBookingThatHasStartedAbortsTheReplacement() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, TODAY, SUNDAY, VenueBookingStatus.CONFIRMED);
        int bookingsBefore = venueBookings.stored.size();

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(new VenueDays(restaurant.id().value(), HOTELS_AND_RESTAURANTS, SATURDAY.atStartOfDay(), SATURDAY))));

        assertThat(result).isEqualTo(new ReplaceResult.AlreadyStarted());
        assertThat(venueBookings.stored).hasSize(bookingsBefore);
    }

    @Test
    void replacingWithoutCurrentOrNextChangesNothing() {
        ReplaceResult result = replace.replace(replaceCommand(UUID.randomUUID(), Optional.empty(), Optional.empty()));

        assertThat(result).isEqualTo(new ReplaceResult.Replaced(Optional.empty()));
    }

    @Test
    void addingAPlaceCreatesTheBookingOfItsKind() {
        UUID event = UUID.randomUUID();

        ReplaceResult room = replace.replace(replaceCommand(event, Optional.empty(),
                Optional.of(roomSlot(SATURDAY, SLOT.start(), SLOT.end()))));
        ReplaceResult venue = replace.replace(replaceCommand(UUID.randomUUID(), Optional.empty(),
                Optional.of(new VenueDays(hotel.id().value(), HOTELS, SATURDAY.atStartOfDay(), SUNDAY))));

        assertThat(((ReplaceResult.Replaced) room).booking().orElseThrow()).isInstanceOf(RoomBookingRef.class);
        assertThat(((ReplaceResult.Replaced) venue).booking().orElseThrow()).isInstanceOf(VenueBookingRef.class);
    }

    @Test
    void movingTheSlotInTheSameRoomCancelsTheCurrentAndBooksTheNext() {
        UUID event = UUID.randomUUID();
        BookingRequest current = storedRequest(event, SATURDAY, BookingRequestStatus.APPROVED);

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new RoomBookingRef(current.id().value(), Optional.empty())),
                Optional.of(roomSlot(SATURDAY, LocalTime.of(20, 0), LocalTime.of(21, 0)))));

        assertThat(result).isInstanceOf(ReplaceResult.Replaced.class);
        assertThat(requests.stored.get(current.id()).status()).isEqualTo(BookingRequestStatus.CANCELLED);
        RoomBookingRef created = (RoomBookingRef) ((ReplaceResult.Replaced) result).booking().orElseThrow();
        assertThat(requests.stored.get(new BookingRequestId(created.bookingRequestId())).status())
                .isEqualTo(BookingRequestStatus.PENDING);
    }

    @Test
    void changingTheVenueCancelsTheCurrentAndConfirmsTheNext() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, SATURDAY, SUNDAY, VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event, Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(new VenueDays(restaurant.id().value(), HOTELS_AND_RESTAURANTS, SATURDAY.atStartOfDay(), SATURDAY))));

        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
        VenueBookingRef created = (VenueBookingRef) ((ReplaceResult.Replaced) result).booking().orElseThrow();
        assertThat(venueBookings.stored.get(new VenueBookingId(created.venueBookingId())).status())
                .isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void changingTheKindOfPlaceFromVenueToRoomCancelsTheVenueAndRequestsTheRoom() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, SATURDAY, SATURDAY, VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event, Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(roomSlot(SATURDAY, SLOT.start(), SLOT.end()))));

        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
        assertThat(((ReplaceResult.Replaced) result).booking().orElseThrow()).isInstanceOf(RoomBookingRef.class);
    }

    @Test
    void removingThePlaceCancelsTheCurrentBooking() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, SATURDAY, SUNDAY, VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new VenueBookingRef(current.id().value())), Optional.empty()));

        assertThat(result).isEqualTo(new ReplaceResult.Replaced(Optional.empty()));
        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void aVenueConflictChangesNothing() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, SATURDAY, SUNDAY, VenueBookingStatus.CONFIRMED);
        storedVenueBooking(restaurant, UUID.randomUUID(), SATURDAY, SATURDAY, VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event, Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(new VenueDays(restaurant.id().value(), HOTELS_AND_RESTAURANTS, SATURDAY.atStartOfDay(), SATURDAY))));

        assertThat(result).isEqualTo(new ReplaceResult.VenueOccupied(List.of(SATURDAY)));
        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void aRoomConflictChangesNothing() {
        UUID event = UUID.randomUUID();
        BookingRequest current = storedRequest(event, SATURDAY, BookingRequestStatus.APPROVED);
        storedRequest(UUID.randomUUID(), SUNDAY, BookingRequestStatus.APPROVED);

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new RoomBookingRef(current.id().value(), Optional.empty())),
                Optional.of(roomSlot(SUNDAY, SLOT.start(), SLOT.end()))));

        assertThat(result).isEqualTo(new ReplaceResult.Occupied(List.of(
                new EventBookingConflict(SUNDAY, SLOT.start(), SLOT.end()))));
        assertThat(requests.stored.get(current.id()).status()).isEqualTo(BookingRequestStatus.APPROVED);
    }

    @Test
    void theOwnCurrentBookingOfTheEventDoesNotConflictWithItsNewSlot() {
        UUID event = UUID.randomUUID();
        BookingRequest current = storedRequest(event, SATURDAY, BookingRequestStatus.APPROVED);

        ReplaceResult result = replace.replace(replaceCommand(event,
                Optional.of(new RoomBookingRef(current.id().value(), Optional.empty())),
                Optional.of(roomSlot(SATURDAY, LocalTime.of(19, 30), LocalTime.of(21, 0)))));

        assertThat(result).isInstanceOf(ReplaceResult.Replaced.class);
    }

    @Test
    void anUnavailablePlaceChangesNothing() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, SATURDAY, SUNDAY, VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event, Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(new VenueDays(restaurant.id().value(), HOTELS, SATURDAY.atStartOfDay(), SATURDAY))));

        assertThat(result).isEqualTo(new ReplaceResult.VenueUnavailable(VenueUnavailable.Reason.KIND_NOT_ALLOWED));
        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void anUnavailableRoomChangesNothing() {
        UUID event = UUID.randomUUID();
        VenueBooking current = storedVenueBooking(hotel, event, SATURDAY, SUNDAY, VenueBookingStatus.CONFIRMED);

        ReplaceResult result = replace.replace(replaceCommand(event, Optional.of(new VenueBookingRef(current.id().value())),
                Optional.of(new RoomSlot(UUID.randomUUID(), SATURDAY, SLOT.start(), SLOT.end()))));

        assertThat(result).isEqualTo(new ReplaceResult.RoomUnavailable(RoomUnavailable.Reason.NOT_FOUND));
        assertThat(venueBookings.stored.get(current.id()).status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }
}
