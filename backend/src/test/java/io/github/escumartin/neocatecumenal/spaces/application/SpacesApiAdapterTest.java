package io.github.escumartin.neocatecumenal.spaces.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import io.github.escumartin.neocatecumenal.spaces.BookingRequestState;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.EventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Booked;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Occupied;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookRoomForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookVenueForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.CancelEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.GetEventBookings;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.ReplaceEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.TransferEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.service.SpacesApiAdapter;
import io.github.escumartin.neocatecumenal.spaces.domain.Conflict;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.TimeSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueOccupied;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SpacesApiAdapterTest {

    private static SpacesApiAdapter adapter(BookRoomForEvent delegate) {
        return adapter(delegate, mock(VenueRepository.class));
    }

    private static SpacesApiAdapter adapter(BookRoomForEvent delegate, VenueRepository venues) {
        return new SpacesApiAdapter(delegate, mock(BookVenueForEvent.class), mock(ReplaceEventBooking.class),
                mock(TransferEventBooking.class), mock(CancelEventBooking.class), mock(GetEventBookings.class),
                mock(BookingRequestRepository.class), mock(VenueBookingRepository.class), venues);
    }

    private static final LocalDate DATE = LocalDate.of(2030, 5, 11);

    private static EventBookingCommand command() {
        return new EventBookingCommand(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                DATE, LocalTime.of(18, 0), LocalTime.of(20, 0), "Opening word");
    }

    @Test
    void aBookedResultPassesThrough() {
        UUID id = UUID.randomUUID();
        BookRoomForEvent delegate = new StubBookRoomForEvent(new Booked(id), null);

        assertThat(adapter(delegate).requestForEvent(command())).isEqualTo(new Booked(id));
    }

    @Test
    void aSlotLostToARaceIsReportedAsOccupiedWithItsConflicts() {
        RoomOccupied raced = new RoomOccupied(List.of(
                new Conflict(DATE, new TimeSlot(LocalTime.of(18, 0), LocalTime.of(19, 0)))));
        BookRoomForEvent delegate = new StubBookRoomForEvent(null, raced);

        EventBookingResult result = adapter(delegate).requestForEvent(command());

        assertThat(result).isEqualTo(new Occupied(List.of(
                new EventBookingConflict(DATE, LocalTime.of(18, 0), LocalTime.of(19, 0)))));
    }

    @Test
    void theStatusQueryIsDelegated() {
        BookRoomForEvent delegate = new StubBookRoomForEvent(null, null);

        assertThat(adapter(delegate).bookingRequestStatus(UUID.randomUUID()))
                .contains(BookingRequestState.APPROVED);
    }

    @Test
    void theKindOfAnExistingVenueIsReported() {
        InMemoryVenues venues = new InMemoryVenues();
        Venue restaurant = venues.save(Venue.create(
                new io.github.escumartin.neocatecumenal.spaces.domain.Actor(
                        new io.github.escumartin.neocatecumenal.spaces.domain.UserId(UUID.randomUUID()),
                        io.github.escumartin.neocatecumenal.spaces.domain.ActorRole.ADMINISTRATOR,
                        new io.github.escumartin.neocatecumenal.spaces.domain.CommunityId(UUID.randomUUID())),
                VenueKind.RESTAURANT, new VenueName("Old mill")));

        assertThat(adapter(new StubBookRoomForEvent(null, null), venues).venueKind(restaurant.id().value()))
                .contains(PlaceKind.RESTAURANT);
    }

    @Test
    void theKindOfAnUnknownVenueIsAbsent() {
        assertThat(adapter(new StubBookRoomForEvent(null, null), new InMemoryVenues())
                .venueKind(UUID.randomUUID())).isEmpty();
    }

    private static List<ILoggingEvent> capture(Runnable action) {
        Logger logger = (Logger) LoggerFactory.getLogger(SpacesApiAdapter.class);
        Level previous = logger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        logger.setLevel(Level.TRACE);
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }
        return appender.list;
    }

    private static Map<String, Object> keysOf(ILoggingEvent event) {
        return event.getKeyValuePairs().stream().collect(Collectors.toMap(pair -> pair.key, pair -> pair.value));
    }

    @Test
    void aRoomSlotLostToARaceIsLoggedAtDebugWithTheRoomId() {
        RoomOccupied raced = new RoomOccupied(List.of(
                new Conflict(DATE, new TimeSlot(LocalTime.of(18, 0), LocalTime.of(19, 0)))));
        EventBookingCommand command = command();

        List<ILoggingEvent> logged = capture(() -> adapter(new StubBookRoomForEvent(null, raced))
                .requestForEvent(command));

        assertThat(logged).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
            assertThat(keysOf(event)).containsEntry("roomId", command.roomId());
        });
    }

    @Test
    void aVenueLostToARaceIsLoggedAtDebugWithTheVenueId() {
        BookVenueForEvent bookVenue = mock(BookVenueForEvent.class);
        VenueBookingCommand command = new VenueBookingCommand(UUID.randomUUID(), UUID.randomUUID(),
                Set.of(PlaceKind.HOTEL), UUID.randomUUID(), DATE.atStartOfDay(), DATE.plusDays(1));
        when(bookVenue.bookVenue(command)).thenThrow(new VenueOccupied(List.of(DATE)));
        SpacesApiAdapter adapter = new SpacesApiAdapter(new StubBookRoomForEvent(null, null), bookVenue,
                mock(ReplaceEventBooking.class), mock(TransferEventBooking.class), mock(CancelEventBooking.class),
                mock(GetEventBookings.class), mock(BookingRequestRepository.class),
                mock(VenueBookingRepository.class), mock(VenueRepository.class));

        List<ILoggingEvent> logged = capture(() -> adapter.bookVenueForEvent(command));

        assertThat(logged).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
            assertThat(keysOf(event)).containsEntry("venueId", command.venueId());
        });
    }

    private record StubBookRoomForEvent(EventBookingResult result, RoomOccupied failure) implements BookRoomForEvent {

        @Override
        public EventBookingResult requestForEvent(EventBookingCommand command) {
            if (failure != null) {
                throw failure;
            }
            return result;
        }

        @Override
        public EventBookingResult requestSeriesForEvents(
                io.github.escumartin.neocatecumenal.spaces.EventSeriesBookingCommand command) {
            return result;
        }

        @Override
        public Optional<BookingRequestState> bookingRequestStatus(UUID bookingRequestId) {
            return Optional.of(BookingRequestState.APPROVED);
        }
    }
}
