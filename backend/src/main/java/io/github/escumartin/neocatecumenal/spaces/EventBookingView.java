package io.github.escumartin.neocatecumenal.spaces;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record EventBookingView(EventBookingState state, Optional<String> rejectionReason, PlaceKind placeKind,
        UUID placeId, String placeName, UUID holderCommunityId) {

    public EventBookingView {
        Objects.requireNonNull(state);
        Objects.requireNonNull(rejectionReason);
        Objects.requireNonNull(placeKind);
        Objects.requireNonNull(placeId);
        Objects.requireNonNull(placeName);
        Objects.requireNonNull(holderCommunityId);
    }
}
