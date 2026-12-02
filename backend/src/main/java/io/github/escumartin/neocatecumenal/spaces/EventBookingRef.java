package io.github.escumartin.neocatecumenal.spaces;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public sealed interface EventBookingRef {

    record RoomBookingRef(UUID bookingRequestId, Optional<UUID> bookingId) implements EventBookingRef {

        public RoomBookingRef {
            Objects.requireNonNull(bookingRequestId);
            Objects.requireNonNull(bookingId);
        }
    }

    record VenueBookingRef(UUID venueBookingId) implements EventBookingRef {

        public VenueBookingRef {
            Objects.requireNonNull(venueBookingId);
        }
    }
}
