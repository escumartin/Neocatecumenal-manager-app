package io.github.escumartin.neocatecumenal.spaces.application;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class InMemoryVenues implements VenueRepository {

    final Map<VenueId, Venue> stored = new LinkedHashMap<>();
    final List<VenueId> lockedForUpdate = new ArrayList<>();
    final List<VenueId> lockedForBooking = new ArrayList<>();

    @Override
    public Optional<Venue> findById(VenueId id) {
        return Optional.ofNullable(stored.get(id)).map(InMemoryVenues::copy);
    }

    @Override
    public Optional<Venue> findByIdForUpdate(VenueId id) {
        lockedForUpdate.add(id);
        return findById(id);
    }

    @Override
    public Optional<Venue> findByIdForBooking(VenueId id) {
        lockedForBooking.add(id);
        return findById(id);
    }

    @Override
    public List<Venue> findAllById(Collection<VenueId> ids) {
        return ids.stream().map(stored::get).filter(java.util.Objects::nonNull).map(InMemoryVenues::copy).toList();
    }

    @Override
    public List<Venue> findAllActive() {
        return stored.values().stream().filter(Venue::active).map(InMemoryVenues::copy).toList();
    }

    @Override
    public boolean existsActiveByKindAndName(VenueKind kind, VenueName name) {
        return stored.values().stream()
                .anyMatch(venue -> venue.active() && venue.kind() == kind && venue.name().sameAs(name));
    }

    @Override
    public Venue save(Venue venue) {
        stored.put(venue.id(), copy(venue));
        return venue;
    }

    private static Venue copy(Venue venue) {
        return Venue.restore(venue.id(), venue.kind(), venue.name(), venue.active());
    }
}
