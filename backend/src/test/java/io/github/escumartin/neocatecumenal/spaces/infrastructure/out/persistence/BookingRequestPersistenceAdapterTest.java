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
import io.github.escumartin.neocatecumenal.spaces.domain.Booking;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequest;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.Reason;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomId;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.spaces.domain.StatusChange;
import io.github.escumartin.neocatecumenal.spaces.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;

class BookingRequestPersistenceAdapterTest {

    private static final LocalDate DATE = LocalDate.of(2030, 5, 18);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));

    private final BookingRequestSpringDataRepository repository = mock(BookingRequestSpringDataRepository.class);
    private final BookingRequestPersistenceAdapter adapter = new BookingRequestPersistenceAdapter(repository);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(BookingRequestPersistenceAdapter.class);
    private final UserId requester = new UserId(UUID.randomUUID());
    private final BookingRequest request = BookingRequest.restore(new BookingRequestId(UUID.randomUUID()),
            new RoomId(UUID.randomUUID()), new CommunityId(UUID.randomUUID()), requester, new Reason("Opening word"),
            null, DATE, DATE, SLOT, BookingRequestStatus.PENDING,
            List.of(new Booking(new BookingId(UUID.randomUUID()), DATE, SLOT, BookingStatus.PENDING)),
            List.of(new StatusChange(null, null, BookingRequestStatus.PENDING, requester,
                    Instant.parse("2030-05-01T08:00:00Z"))));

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
    void anExclusionViolationIsReportedAsRoomOccupied() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("clash", sql("23P01")));

        assertThatThrownBy(() -> adapter.save(request)).isInstanceOf(RoomOccupied.class);
    }

    @Test
    void aDeadlockIsNotReportedAsOccupancy() {
        CannotAcquireLockException deadlock = new CannotAcquireLockException("deadlock", sql("40P01"));
        when(repository.saveAndFlush(any())).thenThrow(deadlock);

        assertThatThrownBy(() -> adapter.save(request)).isSameAs(deadlock);
    }

    @Test
    void aSerializationFailureIsNotReportedAsOccupancy() {
        CannotAcquireLockException serialization = new CannotAcquireLockException("serialization", sql("40001"));
        when(repository.saveAndFlush(any())).thenThrow(serialization);

        assertThatThrownBy(() -> adapter.save(request)).isSameAs(serialization);
    }

    @Test
    void anUnrelatedLockFailureIsNotReportedAsOccupancy() {
        CannotAcquireLockException timeout = new CannotAcquireLockException("timeout", sql("55P03"));
        when(repository.saveAndFlush(any())).thenThrow(timeout);

        assertThatThrownBy(() -> adapter.save(request)).isSameAs(timeout);
    }

    @Test
    void theCollisionIsLoggedAsAWarningWithTheRoomAndTheRequestIds() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("clash", sql("23P01")));

        assertThatThrownBy(() -> adapter.save(request)).isInstanceOf(RoomOccupied.class);

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getKeyValuePairs().stream()
                    .collect(Collectors.toMap(pair -> pair.key, pair -> pair.value)))
                    .containsEntry("roomId", request.roomId().value())
                    .containsEntry("bookingRequestId", request.id().value());
        });
    }
}
