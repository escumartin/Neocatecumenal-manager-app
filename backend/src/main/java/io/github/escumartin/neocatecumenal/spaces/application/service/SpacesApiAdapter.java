package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.BookingRequestState;
import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Occupied;
import io.github.escumartin.neocatecumenal.spaces.EventBookingView;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement;
import io.github.escumartin.neocatecumenal.spaces.EventSeriesBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.ReplaceEventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookRoomForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookVenueForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.CancelEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.GetEventBookings;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.ReplaceEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.TransferEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.Conflict;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueOccupied;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class SpacesApiAdapter implements SpacesApi {

    private static final Logger log = LoggerFactory.getLogger(SpacesApiAdapter.class);

    private final BookRoomForEvent bookRoomForEvent;
    private final BookVenueForEvent bookVenueForEvent;
    private final ReplaceEventBooking replaceEventBooking;
    private final TransferEventBooking transferEventBooking;
    private final CancelEventBooking cancelEventBooking;
    private final GetEventBookings getEventBookings;
    private final BookingRequestRepository requests;
    private final VenueBookingRepository venueBookings;
    private final VenueRepository venues;

    public SpacesApiAdapter(BookRoomForEvent bookRoomForEvent, BookVenueForEvent bookVenueForEvent,
            ReplaceEventBooking replaceEventBooking, TransferEventBooking transferEventBooking,
            CancelEventBooking cancelEventBooking, GetEventBookings getEventBookings,
            BookingRequestRepository requests, VenueBookingRepository venueBookings, VenueRepository venues) {
        this.bookRoomForEvent = bookRoomForEvent;
        this.bookVenueForEvent = bookVenueForEvent;
        this.replaceEventBooking = replaceEventBooking;
        this.transferEventBooking = transferEventBooking;
        this.cancelEventBooking = cancelEventBooking;
        this.getEventBookings = getEventBookings;
        this.requests = requests;
        this.venueBookings = venueBookings;
        this.venues = venues;
    }

    @Override
    public EventBookingResult requestForEvent(EventBookingCommand command) {
        try {
            return bookRoomForEvent.requestForEvent(command);
        } catch (RoomOccupied raced) {
            logRoomRace(command.roomId());
            return occupied(raced.conflicts());
        }
    }

    @Override
    public EventBookingResult requestSeriesForEvents(EventSeriesBookingCommand command) {
        try {
            return bookRoomForEvent.requestSeriesForEvents(command);
        } catch (RoomOccupied raced) {
            logRoomRace(command.roomId());
            return occupied(raced.conflicts());
        }
    }

    @Override
    public VenueBookingResult bookVenueForEvent(VenueBookingCommand command) {
        try {
            return bookVenueForEvent.bookVenue(command);
        } catch (VenueOccupied raced) {
            logVenueRace(command.venueId());
            return new VenueBookingResult.VenueOccupied(raced.dates());
        }
    }

    @Override
    public ReplaceResult replaceEventBooking(ReplaceEventBookingCommand command) {
        try {
            return replaceEventBooking.replace(command);
        } catch (RoomOccupied raced) {
            command.next().filter(EventPlacement.RoomSlot.class::isInstance)
                    .ifPresent(next -> logRoomRace(((EventPlacement.RoomSlot) next).roomId()));
            return new ReplaceResult.Occupied(occupied(raced.conflicts()).conflicts());
        } catch (VenueOccupied raced) {
            command.next().filter(EventPlacement.VenueDays.class::isInstance)
                    .ifPresent(next -> logVenueRace(((EventPlacement.VenueDays) next).venueId()));
            return new ReplaceResult.VenueOccupied(raced.dates());
        }
    }

    @Override
    public TransferOutcome transferEventBooking(EventBookingRef ref, UUID newCommunityId) {
        return transferEventBooking.transfer(ref, newCommunityId);
    }

    @Override
    public CancelOutcome cancelEventBooking(EventBookingRef ref, UUID changedBy) {
        return cancelEventBooking.cancel(ref, changedBy);
    }

    @Override
    public CancelOutcome cancelEventSeriesBooking(EventBookingRef ref, UUID changedBy) {
        return cancelEventBooking.cancelSeries(ref, changedBy);
    }

    @Override
    public Map<EventBookingRef, EventBookingView> eventBookings(Collection<EventBookingRef> refs) {
        return getEventBookings.get(refs);
    }

    @Override
    public Optional<BookingRequestState> bookingRequestStatus(UUID bookingRequestId) {
        return bookRoomForEvent.bookingRequestStatus(bookingRequestId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasBookingRequestsFor(UUID communityId) {
        CommunityId community = new CommunityId(communityId);
        return requests.existsByCommunity(community) || venueBookings.existsByCommunity(community);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PlaceKind> venueKind(UUID venueId) {
        return venues.findById(new VenueId(venueId)).map(venue -> PlaceKind.valueOf(venue.kind().name()));
    }

    private static void logRoomRace(UUID roomId) {
        log.atDebug().addKeyValue("roomId", roomId).log("Franja de salón perdida frente a otra solicitud concurrente");
    }

    private static void logVenueRace(UUID venueId) {
        log.atDebug().addKeyValue("venueId", venueId).log("Días de lugar perdidos frente a otra reserva concurrente");
    }

    static Occupied occupied(List<Conflict> conflicts) {
        return new Occupied(conflicts.stream()
                .map(conflict -> new EventBookingConflict(conflict.date(), conflict.slot().start(),
                        conflict.slot().end()))
                .toList());
    }
}
