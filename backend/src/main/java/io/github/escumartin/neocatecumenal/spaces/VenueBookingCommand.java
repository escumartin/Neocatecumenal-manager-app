package io.github.escumartin.neocatecumenal.spaces;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record VenueBookingCommand(UUID eventId, UUID venueId, Set<PlaceKind> allowedKinds, UUID communityId,
        LocalDateTime startsAt, LocalDate lastDate) {

    public VenueBookingCommand {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(venueId);
        Objects.requireNonNull(communityId);
        Objects.requireNonNull(startsAt);
        Objects.requireNonNull(lastDate);
        allowedKinds = Set.copyOf(allowedKinds);
    }

    public LocalDate firstDate() {
        return startsAt.toLocalDate();
    }
}
