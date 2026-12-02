package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.ActorRole;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueOccupied;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class VenueBookingOverlapIT {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 10, 0);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2030, 5, 19);
    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final int CONTENDERS = 6;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private VenueRepository venues;

    @Autowired
    private VenueBookingRepository bookings;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate venue_booking, venue cascade");
    }

    @Test
    void concurrentTransactionsOnOverlappingDaysLeaveASingleConfirmedBooking() throws Exception {
        Venue hotel = venues.save(Venue.create(new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR,
                COMMUNITY), VenueKind.HOTEL, new VenueName("Sea view")));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger booked = new AtomicInteger();
        AtomicInteger occupied = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(CONTENDERS);
        List<Future<?>> futures = new ArrayList<>();
        for (int contender = 0; contender < CONTENDERS; contender++) {
            LocalDate first = contender % 2 == 0 ? SATURDAY : SUNDAY;
            futures.add(executor.submit(() -> {
                start.await();
                try {
                    transaction.executeWithoutResult(status -> bookings.save(VenueBooking.confirm(hotel, COMMUNITY,
                            new EventId(UUID.randomUUID()), first.atStartOfDay(), SUNDAY, NOW)));
                    booked.incrementAndGet();
                } catch (VenueOccupied raced) {
                    occupied.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        executor.shutdown();

        assertThat(booked.get()).isEqualTo(1);
        assertThat(occupied.get()).isEqualTo(CONTENDERS - 1);
        assertThat(jdbc.queryForObject("select count(*) from venue_booking where status = 'CONFIRMED'",
                Integer.class)).isEqualTo(1);
    }
}
