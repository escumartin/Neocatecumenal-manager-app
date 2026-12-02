package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus;
import io.github.escumartin.neocatecumenal.agenda.domain.PlaceKind;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record EventBookingInfo(EventBookingStatus status, Optional<String> rejectionReason, PlaceKind placeKind,
        UUID placeId, String placeName, CommunityId holder) {

    public EventBookingInfo {
        Objects.requireNonNull(status);
        Objects.requireNonNull(rejectionReason);
        Objects.requireNonNull(placeKind);
        Objects.requireNonNull(placeId);
        Objects.requireNonNull(placeName);
        Objects.requireNonNull(holder);
    }
}
