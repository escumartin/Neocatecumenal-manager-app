package io.github.escumartin.neocatecumenal.spaces.application.port.out;

import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VenueRepository {

    Optional<Venue> findById(VenueId id);

    Optional<Venue> findByIdForUpdate(VenueId id);

    Optional<Venue> findByIdForBooking(VenueId id);

    List<Venue> findAllById(Collection<VenueId> ids);

    List<Venue> findAllActive();

    boolean existsActiveByKindAndName(VenueKind kind, VenueName name);

    Venue save(Venue venue);
}
