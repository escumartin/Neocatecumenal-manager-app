package io.github.escumartin.neocatecumenal.spaces;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public sealed interface VenueBookingResult {

    record VenueBooked(UUID venueBookingId) implements VenueBookingResult {
    }

    record VenueOccupied(List<LocalDate> dates) implements VenueBookingResult {

        public VenueOccupied {
            dates = List.copyOf(dates);
        }
    }

    record VenueUnavailable(Reason reason) implements VenueBookingResult {

        public enum Reason {
            NOT_FOUND,
            INACTIVE,
            KIND_NOT_ALLOWED
        }
    }
}
