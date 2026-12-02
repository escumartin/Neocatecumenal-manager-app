package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingCounter;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

@Component
public class VenueBookingCounterAdapter implements VenueBookingCounter {

    private static final String COUNT_ACTIVE_FUTURE = "select count(*) from venue_booking "
            + "where venue_id = :venueId and status = 'CONFIRMED' and last_date >= :today";

    private final EntityManager entityManager;

    VenueBookingCounterAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public int activeFutureBookings(VenueId venueId, LocalDate today) {
        Number count = (Number) entityManager.createNativeQuery(COUNT_ACTIVE_FUTURE)
                .setParameter("venueId", venueId.value())
                .setParameter("today", today)
                .getSingleResult();
        return count.intValue();
    }
}
