package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import io.github.escumartin.neocatecumenal.spaces.EventBookingView;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.GetEventBookings;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.RoomRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Booking;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequest;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.spaces.domain.RejectionReason;
import io.github.escumartin.neocatecumenal.spaces.domain.Room;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

public class GetEventBookingsService implements GetEventBookings {

    private final RoomRepository rooms;
    private final BookingRequestRepository requests;
    private final VenueRepository venues;
    private final VenueBookingRepository venueBookings;

    public GetEventBookingsService(RoomRepository rooms, BookingRequestRepository requests, VenueRepository venues,
            VenueBookingRepository venueBookings) {
        this.rooms = rooms;
        this.requests = requests;
        this.venues = venues;
        this.venueBookings = venueBookings;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<EventBookingRef, EventBookingView> get(Collection<EventBookingRef> refs) {
        if (refs.isEmpty()) {
            return Map.of();
        }
        Map<BookingRequestId, BookingRequest> requestsById = requests.findAllById(refs.stream()
                .filter(RoomBookingRef.class::isInstance).map(ref -> new BookingRequestId(
                        ((RoomBookingRef) ref).bookingRequestId()))
                .distinct().toList()).stream().collect(Collectors.toMap(BookingRequest::id, Function.identity()));
        Map<RoomId, Room> roomsById = rooms.findAllById(requestsById.values().stream().map(BookingRequest::roomId)
                .distinct().toList()).stream().collect(Collectors.toMap(Room::id, Function.identity()));
        Map<VenueBookingId, VenueBooking> venueBookingsById = venueBookings.findAllById(refs.stream()
                .filter(VenueBookingRef.class::isInstance)
                .map(ref -> new VenueBookingId(((VenueBookingRef) ref).venueBookingId())).distinct().toList())
                .stream().collect(Collectors.toMap(VenueBooking::id, Function.identity()));
        Map<VenueId, Venue> venuesById = venues.findAllById(venueBookingsById.values().stream()
                .map(VenueBooking::venueId).distinct().toList()).stream()
                .collect(Collectors.toMap(Venue::id, Function.identity()));
        Map<EventBookingRef, EventBookingView> views = new LinkedHashMap<>();
        for (EventBookingRef ref : refs) {
            Optional<EventBookingView> view = switch (ref) {
                case RoomBookingRef room -> roomView(room, requestsById, roomsById);
                case VenueBookingRef venue -> venueView(venue, venueBookingsById, venuesById);
            };
            view.ifPresent(found -> views.put(ref, found));
        }
        return views;
    }

    private Optional<EventBookingView> roomView(RoomBookingRef ref, Map<BookingRequestId, BookingRequest> requestsById,
            Map<RoomId, Room> roomsById) {
        BookingRequest request = requestsById.get(new BookingRequestId(ref.bookingRequestId()));
        if (request == null || !roomsById.containsKey(request.roomId())) {
            return Optional.empty();
        }
        Optional<EventBookingState> state = ref.bookingId().map(id -> request.bookings().stream()
                .filter(booking -> booking.id().value().equals(id)).findFirst().map(Booking::status)
                .map(status -> EventBookingState.valueOf(status.name())))
                .orElse(Optional.of(EventBookingState.valueOf(request.status().name())));
        Room room = roomsById.get(request.roomId());
        return state.map(found -> new EventBookingView(found,
                request.rejectionReason().map(RejectionReason::value), PlaceKind.ROOM, room.id().value(),
                room.name().value(), request.communityId().value()));
    }

    private Optional<EventBookingView> venueView(VenueBookingRef ref, Map<VenueBookingId, VenueBooking> bookingsById,
            Map<VenueId, Venue> venuesById) {
        VenueBooking booking = bookingsById.get(new VenueBookingId(ref.venueBookingId()));
        if (booking == null || !venuesById.containsKey(booking.venueId())) {
            return Optional.empty();
        }
        Venue venue = venuesById.get(booking.venueId());
        return Optional.of(new EventBookingView(EventBookingState.valueOf(booking.status().name()),
                Optional.empty(), PlaceKind.valueOf(venue.kind().name()), venue.id().value(), venue.name().value(),
                booking.communityId().value()));
    }
}
