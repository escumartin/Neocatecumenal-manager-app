package io.github.escumartin.neocatecumenal.spaces;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public sealed interface EventBookingResult {

    record Booked(UUID bookingRequestId, Map<UUID, UUID> bookingIdsByEvent) implements EventBookingResult {

        public Booked {
            bookingIdsByEvent = Map.copyOf(bookingIdsByEvent);
        }

        public Booked(UUID bookingRequestId) {
            this(bookingRequestId, Map.of());
        }
    }

    record Occupied(List<EventBookingConflict> conflicts) implements EventBookingResult {

        public Occupied {
            conflicts = List.copyOf(conflicts);
        }
    }

    record RoomUnavailable(Reason reason) implements EventBookingResult {

        public enum Reason {
            NOT_FOUND,
            INACTIVE
        }
    }
}
