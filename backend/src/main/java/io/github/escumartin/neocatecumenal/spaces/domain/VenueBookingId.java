package io.github.escumartin.neocatecumenal.spaces.domain;

import java.util.Objects;
import java.util.UUID;

public record VenueBookingId(UUID value) {

    public VenueBookingId {
        Objects.requireNonNull(value);
    }
}
