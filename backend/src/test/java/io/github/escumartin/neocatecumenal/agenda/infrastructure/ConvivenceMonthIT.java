package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceMonthTaken;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Price;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class ConvivenceMonthIT {

    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(10, 0), LocalTime.of(18, 0));
    private static final EventContentFields CONTENT = new EventContentFields(null, new ConvivenceBody("Bring food"),
            new Price(new BigDecimal("15.00")), null);

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, COMMUNITY);
    private final LocalDate firstSunday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusMonths(2).withDayOfMonth(1)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        jdbc.update("insert into identity_community (id, number, active) values (?, 1, true) "
                + "on conflict (id) do nothing", COMMUNITY.value());
    }

    private void createOn(LocalDate sunday) {
        createEvent.create(moderator, null, EventType.CONVIVENCE, new EventTitle("Convivence"),
                new EventSchedule.SingleDay(sunday, SLOT), new EventPlace.NoPlace(), CONTENT);
    }

    private int convivences() {
        return jdbc.queryForObject("select count(*) from event where type = 'CONVIVENCE'", Integer.class);
    }

    @Test
    void twoConcurrentCreationsInTheSameMonthLeaveOnlyOne() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Boolean>> attempts = new ArrayList<>();
        for (LocalDate sunday : List.of(firstSunday, firstSunday.plusWeeks(1))) {
            attempts.add(() -> {
                start.await();
                try {
                    createOn(sunday);
                    return true;
                } catch (ConvivenceMonthTaken taken) {
                    return false;
                }
            });
        }
        List<Future<Boolean>> results = attempts.stream().map(pool::submit).toList();
        start.countDown();
        int created = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                created++;
            }
        }
        pool.shutdown();

        assertThat(created).isEqualTo(1);
        assertThat(convivences()).isEqualTo(1);
    }

    @Test
    void theMonthIsTheOneInWhichTheEventStartsAndNotTheOneInWhichItEnds() {
        YearMonth startMonth = YearMonth.from(firstSunday);
        while (startMonth.atEndOfMonth().getDayOfWeek() != DayOfWeek.SATURDAY) {
            startMonth = startMonth.plusMonths(1);
        }
        LocalDate saturday = startMonth.atEndOfMonth();
        VenueId hotel = new VenueId(UUID.randomUUID());
        jdbc.update("insert into venue (id, kind, name, active, version, created_at) "
                + "values (?, 'HOTEL', 'Sea view', true, 0, now())", hotel.value());
        createEvent.create(moderator, null, EventType.CONVIVENCE, new EventTitle("Convivence"),
                new EventSchedule.FullDays(saturday, saturday.plusDays(1)), new EventPlace.VenuePlace(hotel, null),
                CONTENT);
        LocalDate sundayOfStartMonth = startMonth.atDay(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        assertThatThrownBy(() -> createOn(sundayOfStartMonth)).isInstanceOf(ConvivenceMonthTaken.class);
        createOn(saturday.plusDays(1));

        assertThat(convivences()).isEqualTo(2);
    }

    @Test
    void legacyDuplicatesInTheSameMonthAreKeptAndNewOnesAreRejected() {
        for (int week = 0; week < 2; week++) {
            jdbc.update("insert into event (id, community_id, type, title, event_date, start_time, end_time, "
                    + "created_at, version) values (?, ?, 'CONVIVENCE', 'Convivence', ?, '10:00'::time, "
                    + "'18:00'::time, now(), 0)", UUID.randomUUID(), COMMUNITY.value(), firstSunday.plusWeeks(week));
        }

        assertThat(convivences()).isEqualTo(2);
        assertThatThrownBy(() -> createOn(firstSunday.plusWeeks(2))).isInstanceOf(ConvivenceMonthTaken.class);
        assertThat(convivences()).isEqualTo(2);
    }
}
