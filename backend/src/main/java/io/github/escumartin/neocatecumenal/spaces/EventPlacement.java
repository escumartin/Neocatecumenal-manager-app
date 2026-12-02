package io.github.escumartin.neocatecumenal.spaces;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public sealed interface EventPlacement {

    record RoomSlot(UUID roomId, LocalDate date, LocalTime startTime, LocalTime endTime) implements EventPlacement {

        public RoomSlot {
            Objects.requireNonNull(roomId);
            Objects.requireNonNull(date);
            Objects.requireNonNull(startTime);
            Objects.requireNonNull(endTime);
        }
    }

    record VenueDays(UUID venueId, Set<PlaceKind> allowedKinds, LocalDateTime startsAt, LocalDate lastDate)
            implements EventPlacement {

        public VenueDays {
            Objects.requireNonNull(venueId);
            Objects.requireNonNull(startsAt);
            Objects.requireNonNull(lastDate);
            allowedKinds = Set.copyOf(allowedKinds);
        }

        public LocalDate firstDate() {
            return startsAt.toLocalDate();
        }
    }
}
