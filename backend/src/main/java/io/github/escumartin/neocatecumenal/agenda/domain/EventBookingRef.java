package io.github.escumartin.neocatecumenal.agenda.domain;

import java.util.Objects;
import java.util.Optional;

public sealed interface EventBookingRef {

    record RoomBookingRef(BookingRequestId bookingRequestId, Optional<BookingId> occurrence)
            implements EventBookingRef {

        public RoomBookingRef {
            Objects.requireNonNull(bookingRequestId);
            Objects.requireNonNull(occurrence);
        }
    }

    record VenueBookingRef(VenueBookingId venueBookingId) implements EventBookingRef {

        public VenueBookingRef {
            Objects.requireNonNull(venueBookingId);
        }
    }
}
