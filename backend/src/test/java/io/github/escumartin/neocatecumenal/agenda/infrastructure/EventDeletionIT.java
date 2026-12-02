package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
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
class EventDeletionIT {

    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private DeleteEvent deleteEvent;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, COMMUNITY);
    private final LocalDate monday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

    private RoomId room;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, booking_status_change, booking, booking_request, room cascade");
        jdbc.update("insert into identity_community (id, number, active) values (?, 1, true) "
                + "on conflict (id) do nothing", COMMUNITY.value());
        room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, 'Main hall', true, 0, now())",
                room.value());
    }

    private EventDetails createWord(LocalDate date) {
        return createEvent.create(moderator, null, EventType.WORD, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(date, SLOT), new EventPlace.RoomPlace(room),
                new WordContent(new Readings("Psalm 1"), null));
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void deletingAWordCancelsItsRequestAndFreesTheSlot() {
        EventDetails word = createWord(monday);

        deleteEvent.delete(moderator, word.event().id(), EditScope.OCCURRENCE);

        assertThat(count("event")).isZero();
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("CANCELLED");
        assertThat(createWord(monday).event().id()).isNotEqualTo(word.event().id());
    }

    @Test
    void deletingAWordThatAlreadyStartedDeletesTheEventAndKeepsTheBookingAsItWas() {
        EventDetails word = createWord(monday);
        jdbc.update("update event set event_date = current_date - 7 where id = ?", word.event().id().value());
        jdbc.update("update booking set booking_date = current_date - 7, status = 'APPROVED'");
        jdbc.update("update booking_request set status = 'APPROVED'");

        deleteEvent.delete(moderator, word.event().id(), EditScope.OCCURRENCE);

        assertThat(count("event")).isZero();
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("APPROVED");
        assertThat(count("booking")).isEqualTo(1);
    }

    @Test
    void aForbiddenDeletionChangesNothing() {
        EventDetails word = createWord(monday);
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, COMMUNITY);

        assertThatThrownBy(() -> deleteEvent.delete(registered, word.event().id(), EditScope.OCCURRENCE))
                .isInstanceOf(AgendaForbidden.class);

        assertThat(count("event")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("PENDING");
    }

    @Test
    void theFreedSlotCannotBeUsedTwiceOnceTaken() {
        EventDetails word = createWord(monday);
        deleteEvent.delete(moderator, word.event().id(), EditScope.OCCURRENCE);
        createWord(monday);

        assertThatThrownBy(() -> createWord(monday)).isInstanceOf(RoomOccupied.class);
    }
}
