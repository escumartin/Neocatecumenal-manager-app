package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueBooked;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.ActorRole;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class VenueBookingRaceIT {

    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2030, 5, 19);
    private static final int CONTENDERS = 3;
    private static final int ROUNDS = 15;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private SpacesApi spacesApi;

    @Autowired
    private VenueRepository venues;

    @MockitoSpyBean
    private VenueBookingRepository venueBookings;

    @Autowired
    private JdbcTemplate jdbc;

    private Venue hotel;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate venue_booking, venue cascade");
        hotel = venues.save(Venue.create(new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, COMMUNITY),
                VenueKind.HOTEL, new VenueName("Sea view")));
    }

    private VenueBookingCommand command() {
        return new VenueBookingCommand(UUID.randomUUID(), hotel.id().value(), Set.of(PlaceKind.HOTEL),
                COMMUNITY.value(), SATURDAY.atStartOfDay(), SUNDAY);
    }

    private List<VenueBookingResult> bookSimultaneously() throws Exception {
        CyclicBarrier start = new CyclicBarrier(CONTENDERS);
        ExecutorService executor = Executors.newFixedThreadPool(CONTENDERS);
        try {
            List<Future<VenueBookingResult>> futures = new ArrayList<>();
            for (int contender = 0; contender < CONTENDERS; contender++) {
                VenueBookingCommand command = command();
                futures.add(executor.submit(() -> {
                    start.await();
                    return spacesApi.bookVenueForEvent(command);
                }));
            }
            List<VenueBookingResult> results = new ArrayList<>();
            for (Future<VenueBookingResult> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private long deadlocks() {
        jdbc.execute("select pg_stat_force_next_flush()");
        jdbc.execute("select pg_stat_clear_snapshot()");
        Long count = jdbc.queryForObject(
                "select deadlocks from pg_stat_database where datname = current_database()", Long.class);
        return count == null ? 0 : count;
    }

    private void assertOneWinnerPerRound(boolean stubbedConflictCheck) throws Exception {
        if (stubbedConflictCheck) {
            doReturn(List.of()).when(venueBookings).findConflicts(any(), any(), any(), any());
        }
        long before = deadlocks();
        for (int round = 0; round < ROUNDS; round++) {
            jdbc.execute("truncate venue_booking");
            List<VenueBookingResult> results = bookSimultaneously();
            assertThat(results).filteredOn(result -> result instanceof VenueBooked).hasSize(1);
            assertThat(results).filteredOn(result -> result instanceof VenueOccupied).hasSize(CONTENDERS - 1);
        }
        assertThat(deadlocks()).as("deadlocks detected by PostgreSQL (40P01)").isEqualTo(before);
    }

    @Test
    void repeatedRacesForTheSameDaysLeaveOneConfirmedBookingWithoutDeadlock() throws Exception {
        assertOneWinnerPerRound(false);
    }

    @Test
    void bookingsThatBothPassTheConflictCheckAreSerializedWithoutDeadlock() throws Exception {
        assertOneWinnerPerRound(true);
    }
}
