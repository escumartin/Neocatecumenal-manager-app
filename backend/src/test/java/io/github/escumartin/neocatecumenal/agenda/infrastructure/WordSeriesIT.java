package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateWordSeries;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTextsCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTexts;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleClaim;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WeeklyRecurrence;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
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
class WordSeriesIT {

    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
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
    private CreateEvent createEvent;

    @Autowired
    private EditSeriesTexts editSeriesTexts;

    @Autowired
    private DeleteEvent deleteEvent;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderatorA = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, A);
    private final Actor moderatorB = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, B);
    private final LocalDate monday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(30)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

    private RoomId room;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        int number = 1;
        for (CommunityId community : new CommunityId[] {A, B}) {
            jdbc.update("insert into identity_community (id, number, active) values (?, ?, true) "
                    + "on conflict (id) do nothing", community.value(), number++);
        }
        room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, 'Main hall', true, 0, now())",
                room.value());
    }

    private EventDetails createSeries(Actor actor, int weeks) {
        return createWordSeries.create(actor, null, EventType.WORD, WORD, new EventSchedule.SingleDay(monday, SLOT),
                new EventPlace.RoomPlace(room), READINGS, new WeeklyRecurrence(monday.plusWeeks(weeks - 1)));
    }

    private List<UUID> occurrenceIds() {
        return jdbc.queryForList("select id from event order by event_date", UUID.class);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void everyOccurrenceKeepsTheSeriesRequestAndItsOwnBookingId() {
        createSeries(moderatorA, 8);

        assertThat(count("booking_request")).isEqualTo(1);
        assertThat(count("booking")).isEqualTo(8);
        assertThat(jdbc.queryForObject("select count(distinct booking_request_id) from event", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from event e join booking b on b.id = e.booking_id "
                + "and b.event_id = e.id and b.booking_date = e.event_date", Integer.class)).isEqualTo(8);
    }

    @Test
    void aConflictOnAnyOccurrenceLeavesNeitherEventsNorRequest() {
        createEvent.create(moderatorB, null, EventType.WORD, new EventTitle("Penitencial"),
                new EventSchedule.SingleDay(monday.plusWeeks(5), new TimeSlot(LocalTime.of(19, 0),
                        LocalTime.of(21, 0))), new EventPlace.RoomPlace(room), READINGS);

        assertThatThrownBy(() -> createSeries(moderatorA, 8)).isInstanceOfSatisfying(RoomOccupied.class,
                failure -> assertThat(failure.conflicts()).extracting(conflict -> conflict.date())
                        .containsExactly(monday.plusWeeks(5)));

        assertThat(count("event")).isEqualTo(1);
        assertThat(count("booking_request")).isEqualTo(1);
        assertThat(count("booking")).isEqualTo(1);
    }

    @Test
    void deletingOneOccurrenceCancelsOnlyItsBooking() {
        createSeries(moderatorA, 8);
        UUID third = occurrenceIds().get(2);

        deleteEvent.delete(moderatorA, new EventId(third), EditScope.OCCURRENCE);

        assertThat(count("event")).isEqualTo(7);
        assertThat(jdbc.queryForList("select event_id from booking where status = 'CANCELLED'", UUID.class))
                .containsExactly(third);
        assertThat(count("booking where status = 'PENDING'")).isEqualTo(7);
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("PENDING");
    }

    @Test
    void deletingTheSeriesFromTheFirstOccurrenceCancelsTheRequest() {
        createSeries(moderatorA, 8);

        deleteEvent.delete(moderatorA, new EventId(occurrenceIds().get(0)), EditScope.SERIES);

        assertThat(count("event")).isZero();
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("CANCELLED");
        assertThat(count("booking where status = 'CANCELLED'")).isEqualTo(8);
    }

    @Test
    void deletingTheSeriesFromAnOccurrenceCancelsOnlyItsBookingAndTheLaterOnes() {
        createSeries(moderatorA, 8);

        deleteEvent.delete(moderatorA, new EventId(occurrenceIds().get(4)), EditScope.SERIES);

        assertThat(count("event")).isEqualTo(4);
        assertThat(count("booking where status = 'CANCELLED'")).isEqualTo(4);
        assertThat(count("booking where status = 'PENDING'")).isEqualTo(4);
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("PENDING");
    }

    @Test
    void deletingTheSeriesKeepsTheOccurrencesThatAlreadyStartedWithTheirBookings() {
        createSeries(moderatorA, 8);
        List<UUID> ids = occurrenceIds();
        LocalDate past = LocalDate.now(ZoneId.of("Europe/Madrid")).minusWeeks(3).with(
                TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int index = 0; index < 2; index++) {
            LocalDate date = past.minusWeeks(2 - index);
            jdbc.update("update event set event_date = ? where id = ?", Date.valueOf(date), ids.get(index));
            jdbc.update("update booking set booking_date = ? where event_id = ?", Date.valueOf(date), ids.get(index));
        }

        deleteEvent.delete(moderatorA, new EventId(ids.get(5)), EditScope.SERIES);

        assertThat(occurrenceIds()).containsExactlyInAnyOrderElementsOf(ids.subList(0, 5));
        assertThat(jdbc.queryForList("select status from booking where event_id in (?, ?)", String.class,
                ids.get(0), ids.get(1))).containsOnly("PENDING");
        assertThat(count("booking where status = 'CANCELLED'")).isEqualTo(3);
    }

    @Test
    void editingTheTextsOfTheSeriesDoesNotTouchTheBookings() {
        createSeries(moderatorA, 8);
        List<UUID> ids = occurrenceIds();
        List<String> bookingsBefore = jdbc.queryForList("select id || ' ' || status || ' ' || booking_date from "
                + "booking order by booking_date", String.class);

        editSeriesTexts.edit(moderatorA, new EventId(ids.get(1)), new EditSeriesTextsCommand(0, new EventTitle(
                "Penitencial"), new EventContentFields(new Readings("Psalm 51"), null, null, null),
                SeriesScheduleClaim.none()));

        assertThat(jdbc.queryForList("select distinct title || ' ' || readings from event", String.class))
                .containsExactlyInAnyOrder("Palabra Psalm 1", "Penitencial Psalm 51");
        assertThat(jdbc.queryForList("select id || ' ' || status || ' ' || booking_date from booking "
                + "order by booking_date", String.class)).isEqualTo(bookingsBefore);
    }
}
