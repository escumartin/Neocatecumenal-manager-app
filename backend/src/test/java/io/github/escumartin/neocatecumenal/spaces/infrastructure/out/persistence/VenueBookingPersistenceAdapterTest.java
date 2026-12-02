package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueOccupied;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;

class VenueBookingPersistenceAdapterTest {

    private final VenueBookingSpringDataRepository repository = mock(VenueBookingSpringDataRepository.class);
    private final VenueBookingPersistenceAdapter adapter = new VenueBookingPersistenceAdapter(repository,
            Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"), ZoneOffset.UTC));
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(VenueBookingPersistenceAdapter.class);
    private final VenueBooking booking = VenueBooking.restore(new VenueBookingId(UUID.randomUUID()),
            new VenueId(UUID.randomUUID()), new CommunityId(UUID.randomUUID()), new EventId(UUID.randomUUID()),
            LocalDate.of(2030, 5, 18).atStartOfDay(), LocalDate.of(2030, 5, 19), VenueBookingStatus.CONFIRMED);

    @BeforeEach
    void setUp() {
        logger.setLevel(Level.TRACE);
        appender.start();
        logger.addAppender(appender);
        when(repository.findById(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
    }

    private static SQLException sql(String state) {
        return new SQLException("failure", state);
    }

    @Test
    void anExclusionViolationIsReportedAsVenueOccupied() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("clash", sql("23P01")));

        assertThatThrownBy(() -> adapter.save(booking)).isInstanceOf(VenueOccupied.class);
    }

    @Test
    void aDeadlockIsNotReportedAsOccupancy() {
        CannotAcquireLockException deadlock = new CannotAcquireLockException("deadlock", sql("40P01"));
        when(repository.saveAndFlush(any())).thenThrow(deadlock);

        assertThatThrownBy(() -> adapter.save(booking)).isSameAs(deadlock);
    }

    @Test
    void theCollisionIsLoggedAsAWarningWithTheVenueAndTheBookingIds() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("clash", sql("23P01")));

        assertThatThrownBy(() -> adapter.save(booking)).isInstanceOf(VenueOccupied.class);

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getKeyValuePairs().stream()
                    .collect(Collectors.toMap(pair -> pair.key, pair -> pair.value)))
                    .containsEntry("venueId", booking.venueId().value())
                    .containsEntry("venueBookingId", booking.id().value());
        });
    }
}
