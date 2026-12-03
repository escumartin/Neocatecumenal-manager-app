package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNameTaken;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomConcurrentlyModified;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

@Component
public class VenuePersistenceAdapter implements VenueRepository {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String ACTIVE_NAME_INDEX = "uk_venue_active_kind_name";

    private final VenueSpringDataRepository repository;
    private final Clock clock;

    VenuePersistenceAdapter(VenueSpringDataRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Optional<Venue> findById(VenueId id) {
        return repository.findById(id.value()).map(VenuePersistenceAdapter::toDomain);
    }

    @Override
    public Optional<Venue> findByIdForUpdate(VenueId id) {
        return repository.findByIdForUpdate(id.value()).map(VenuePersistenceAdapter::toDomain);
    }

    @Override
    public Optional<Venue> findByIdForBooking(VenueId id) {
        return repository.findByIdForBooking(id.value()).map(VenuePersistenceAdapter::toDomain);
    }

    @Override
    public List<Venue> findAllById(Collection<VenueId> ids) {
        return repository.findAllById(ids.stream().map(VenueId::value).toList()).stream()
                .map(VenuePersistenceAdapter::toDomain).toList();
    }

    @Override
    public List<Venue> findAllActive() {
        return repository.findAllActive().stream().map(VenuePersistenceAdapter::toDomain).toList();
    }

    @Override
    public boolean existsActiveByKindAndName(VenueKind kind, VenueName name) {
        return repository.existsActiveByKindAndName(kind, name.value());
    }

    @Override
    public Venue save(Venue venue) {
        VenueEntity entity = repository.findById(venue.id().value()).orElseGet(() -> created(venue));
        entity.name = venue.name().value();
        entity.active = venue.active();
        try {
            return toDomain(repository.saveAndFlush(entity));
        } catch (DataIntegrityViolationException failure) {
            if (isActiveNameViolation(failure)) {
                throw new VenueNameTaken();
            }
            throw failure;
        } catch (OptimisticLockingFailureException failure) {
            throw new RoomConcurrentlyModified();
        }
    }

    private VenueEntity created(Venue venue) {
        VenueEntity entity = new VenueEntity();
        entity.id = venue.id().value();
        entity.kind = venue.kind();
        entity.createdAt = clock.instant();
        return entity;
    }

    private static boolean isActiveNameViolation(DataIntegrityViolationException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return UNIQUE_VIOLATION.equals(violation.getSQLState())
                        && ACTIVE_NAME_INDEX.equals(violation.getConstraintName());
            }
        }
        return false;
    }

    private static Venue toDomain(VenueEntity entity) {
        return Venue.restore(new VenueId(entity.id), entity.kind, new VenueName(entity.name), entity.active);
    }
}
