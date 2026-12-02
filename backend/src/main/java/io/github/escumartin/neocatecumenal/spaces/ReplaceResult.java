package io.github.escumartin.neocatecumenal.spaces;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public sealed interface ReplaceResult {

    record Replaced(Optional<EventBookingRef> booking) implements ReplaceResult {
    }

    record Occupied(List<EventBookingConflict> conflicts) implements ReplaceResult {

        public Occupied {
            conflicts = List.copyOf(conflicts);
        }
    }

    record VenueOccupied(List<LocalDate> dates) implements ReplaceResult {

        public VenueOccupied {
            dates = List.copyOf(dates);
        }
    }

    record AlreadyStarted() implements ReplaceResult {
    }

    record RoomUnavailable(EventBookingResult.RoomUnavailable.Reason reason) implements ReplaceResult {
    }

    record VenueUnavailable(VenueBookingResult.VenueUnavailable.Reason reason) implements ReplaceResult {
    }
}
