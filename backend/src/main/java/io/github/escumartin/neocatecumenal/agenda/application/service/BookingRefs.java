package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.domain.BookingId;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueBookingId;

final class BookingRefs {

    private BookingRefs() {
    }

    static io.github.escumartin.neocatecumenal.spaces.EventBookingRef toSpaces(EventBookingRef ref) {
        return switch (ref) {
            case EventBookingRef.RoomBookingRef room ->
                new io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef(
                        room.bookingRequestId().value(), room.occurrence().map(BookingId::value));
            case EventBookingRef.VenueBookingRef venue ->
                new io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef(
                        venue.venueBookingId().value());
        };
    }

    static EventBookingRef toDomain(io.github.escumartin.neocatecumenal.spaces.EventBookingRef ref) {
        return switch (ref) {
            case io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef room ->
                new EventBookingRef.RoomBookingRef(new BookingRequestId(room.bookingRequestId()),
                        room.bookingId().map(BookingId::new));
            case io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef venue ->
                new EventBookingRef.VenueBookingRef(new VenueBookingId(venue.venueBookingId()));
        };
    }
}
