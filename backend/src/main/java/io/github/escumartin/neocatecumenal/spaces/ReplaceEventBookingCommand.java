package io.github.escumartin.neocatecumenal.spaces;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record ReplaceEventBookingCommand(UUID eventId, Optional<EventBookingRef> current,
        Optional<EventPlacement> next, UUID communityId, UUID changedBy, String reason) {

    public ReplaceEventBookingCommand {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(current);
        Objects.requireNonNull(next);
        Objects.requireNonNull(communityId);
        Objects.requireNonNull(changedBy);
        Objects.requireNonNull(reason);
    }
}
