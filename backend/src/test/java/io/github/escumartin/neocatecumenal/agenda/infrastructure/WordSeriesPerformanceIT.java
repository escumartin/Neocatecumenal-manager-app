package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateWordSeries;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetailsPage;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.ListUpcomingEvents;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WeeklyRecurrence;
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Testcontainers
class WordSeriesPerformanceIT {

    private static final int WARM_UP_RUNS = 3;
    private static final int MEASURED_RUNS = 20;
    private static final int LONGEST_SERIES = 53;
    private static final Duration SERIES_CREATION_P95 = Duration.ofMillis(500);
    private static final long MAXIMUM_LISTING_STATEMENTS = 10;
    private static final Duration LISTING_P95 = Duration.ofMillis(300);
    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final EventTitle WORD = new EventTitle("Palabra");
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final EventContentFields READINGS = new EventContentFields(new Readings("Psalm 1"), null, null,
            null);

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateWordSeries createWordSeries;

    @Autowired
    private ListUpcomingEvents listUpcomingEvents;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, A);
    private final LocalDate monday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(30)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        jdbc.update("insert into identity_community (id, number, active) values (?, 1, true) on conflict (id) do "
                + "nothing", A.value());
    }

    private RoomId newRoom() {
        RoomId room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, ?, true, 0, now())",
                room.value(), "Room " + room.value());
        return room;
    }

    private void createSeries(RoomId room, int occurrences) {
        createWordSeries.create(moderator, null, EventType.WORD, WORD, new EventSchedule.SingleDay(monday, SLOT),
                new EventPlace.RoomPlace(room), READINGS, new WeeklyRecurrence(monday.plusWeeks(occurrences - 1)));
    }

    private static Duration percentile95(List<Duration> samples) {
        List<Duration> sorted = new ArrayList<>(samples);
        Collections.sort(sorted);
        return sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    }

    @Test
    void aSeriesOfFiftyThreeOccurrencesIsCreatedInUnderHalfASecondAtTheNinetyFifthPercentile() {
        List<Duration> samples = new ArrayList<>();
        for (int run = 0; run < WARM_UP_RUNS + MEASURED_RUNS; run++) {
            RoomId room = newRoom();
            long started = System.nanoTime();
            createSeries(room, LONGEST_SERIES);
            Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
            if (run >= WARM_UP_RUNS) {
                samples.add(elapsed);
            }
        }

        assertThat(jdbc.queryForObject("select count(*) from event", Integer.class))
                .isEqualTo((WARM_UP_RUNS + MEASURED_RUNS) * LONGEST_SERIES);
        assertThat(percentile95(samples)).isLessThan(SERIES_CREATION_P95);
    }

    @Test
    void theListingOfAboutAHundredEventsIsFastAndUsesASingleBatchedLookupInSpaces() {
        createSeries(newRoom(), LONGEST_SERIES);
        createSeries(newRoom(), LONGEST_SERIES);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        List<Duration> samples = new ArrayList<>();
        long statements = 0;
        EventDetailsPage page = null;
        for (int run = 0; run < WARM_UP_RUNS + MEASURED_RUNS; run++) {
            statistics.clear();
            long started = System.nanoTime();
            page = listUpcomingEvents.list(moderator, null, 0, 100);
            Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
            if (run >= WARM_UP_RUNS) {
                samples.add(elapsed);
            }
            statements = statistics.getPrepareStatementCount();
        }

        assertThat(page.items()).hasSize(100);
        assertThat(page.total()).isEqualTo(2 * LONGEST_SERIES);
        assertThat(statements).isLessThanOrEqualTo(MAXIMUM_LISTING_STATEMENTS);
        assertThat(percentile95(samples)).isLessThan(LISTING_P95);
    }
}
