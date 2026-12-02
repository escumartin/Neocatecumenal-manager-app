package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueOccupied;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class VenueBookingPersistenceAdapter implements VenueBookingRepository {

    private static final Logger log = LoggerFactory.getLogger(VenueBookingPersistenceAdapter.class);
    private static final String EXCLUSION_VIOLATION = "23P01";

    private final VenueBookingSpringDataRepository repository;
    private final Clock clock;

    VenueBookingPersistenceAdapter(VenueBookingSpringDataRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public VenueBooking save(VenueBooking booking) {
        VenueBookingEntity entity = repository.findById(booking.id().value()).orElseGet(() -> created(booking));
        entity.communityId = booking.communityId().value();
        entity.status = booking.status();
        try {
            return toDomain(repository.saveAndFlush(entity));
        } catch (DataAccessException failure) {
            if (collidesOnDays(failure)) {
                log.atWarn().addKeyValue("venueId", booking.venueId().value())
                        .addKeyValue("venueBookingId", booking.id().value())
                        .log("Colisión de días detectada por la base de datos");
                throw new VenueOccupied(List.of());
            }
            throw failure;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VenueBooking> findById(VenueBookingId id) {
        return repository.findById(id.value()).map(VenueBookingPersistenceAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VenueBooking> findAllById(Collection<VenueBookingId> ids) {
        return repository.findAllById(ids.stream().map(VenueBookingId::value).toList()).stream()
                .map(VenueBookingPersistenceAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VenueBooking> findActiveByEventId(EventId eventId) {
        return repository.findConfirmedByEventId(eventId.value()).map(VenueBookingPersistenceAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LocalDate> findConflicts(VenueId venueId, LocalDate firstDate, LocalDate lastDate,
            Optional<EventId> excludedEventId) {
        List<VenueBookingEntity> overlapping = excludedEventId
                .map(excluded -> repository.findOverlappingExcluding(venueId.value(), firstDate, lastDate,
                        excluded.value()))
                .orElseGet(() -> repository.findOverlapping(venueId.value(), firstDate, lastDate));
        return firstDate.datesUntil(lastDate.plusDays(1))
                .filter(day -> overlapping.stream()
                        .anyMatch(booking -> !day.isBefore(booking.firstDate) && !day.isAfter(booking.lastDate)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByCommunity(CommunityId communityId) {
        return repository.existsByCommunityId(communityId.value());
    }

    @Override
    @Transactional
    public int deleteWithLastDateBefore(LocalDate date) {
        return repository.deleteWithLastDateBefore(date);
    }

    private VenueBookingEntity created(VenueBooking booking) {
        VenueBookingEntity entity = new VenueBookingEntity();
        entity.id = booking.id().value();
        entity.venueId = booking.venueId().value();
        entity.eventId = booking.eventId().value();
        entity.firstDate = booking.firstDate();
        entity.startsAt = booking.startsAt();
        entity.lastDate = booking.lastDate();
        entity.createdAt = clock.instant();
        return entity;
    }

    private static boolean collidesOnDays(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && EXCLUSION_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private static VenueBooking toDomain(VenueBookingEntity entity) {
        return VenueBooking.restore(new VenueBookingId(entity.id), new VenueId(entity.venueId),
                new CommunityId(entity.communityId), new EventId(entity.eventId),
                entity.startsAt != null ? entity.startsAt : entity.firstDate.atStartOfDay(), entity.lastDate,
                entity.status);
    }
}
