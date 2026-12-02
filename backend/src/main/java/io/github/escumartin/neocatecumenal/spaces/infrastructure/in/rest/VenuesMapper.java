package io.github.escumartin.neocatecumenal.spaces.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.model.Venue;
import io.github.escumartin.neocatecumenal.generated.model.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;

final class VenuesMapper {

    private VenuesMapper() {
    }

    static Venue toResponse(io.github.escumartin.neocatecumenal.spaces.domain.Venue venue) {
        return new Venue().id(venue.id().value()).kind(VenueKind.fromValue(venue.kind().name()))
                .name(venue.name().value()).active(venue.active());
    }

    static VenueName toName(String name) {
        return new VenueName(name);
    }

    static io.github.escumartin.neocatecumenal.spaces.domain.VenueKind toKind(VenueKind kind) {
        return io.github.escumartin.neocatecumenal.spaces.domain.VenueKind.valueOf(kind.getValue());
    }
}
