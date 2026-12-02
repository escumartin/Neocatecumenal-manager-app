package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class EventReplacementIT {

    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER_COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final TimeSlot LATER_SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private EditEvent editEvent;

    @MockitoSpyBean
    private EventRepository events;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, COMMUNITY);
    private final Actor otherModerator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR,
            OTHER_COMMUNITY);
    private final LocalDate monday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

    private RoomId room;
    private EventDetails word;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, booking_status_change, booking, booking_request, room cascade");
        for (CommunityId community : new CommunityId[] {COMMUNITY, OTHER_COMMUNITY}) {
            jdbc.update("insert into identity_community (id, number, active) values (?, ?, true) "
                    + "on conflict (id) do nothing", community.value(), community.equals(COMMUNITY) ? 1 : 2);
        }
        room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, 'Main hall', true, 0, now())",
                room.value());
        word = createWord(moderator, monday, SLOT);
    }

    private EventDetails createWord(Actor actor, LocalDate date, TimeSlot slot) {
        return createEvent.create(actor, null, EventType.WORD, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(date, slot), new EventPlace.RoomPlace(room),
                new WordContent(new Readings("Psalm 1"), null));
    }

    private EventDetails move(long version, LocalDate date, TimeSlot slot) {
        return editEvent.edit(moderator, word.event().id(), new EditEventCommand(version, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(date, slot), new EventPlace.RoomPlace(room),
                new EventContentFields(new Readings("Psalm 1"), null, null, null)));
    }

    private UUID currentRequest() {
        return jdbc.queryForObject("select booking_request_id from event where id = ?", UUID.class,
                word.event().id().value());
    }

    private String statusOf(UUID request) {
        return jdbc.queryForObject("select status from booking_request where id = ?", String.class, request);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void movingToAFreeSlotCancelsThePreviousRequestAndCreatesAPendingOne() {
        UUID previous = currentRequest();

        move(0, monday, LATER_SLOT);

        assertThat(statusOf(previous)).isEqualTo("CANCELLED");
        assertThat(statusOf(currentRequest())).isEqualTo("PENDING");
        assertThat(currentRequest()).isNotEqualTo(previous);
        assertThat(count("booking_request")).isEqualTo(2);
    }

    @Test
    void movingOverlappingItsOwnSlotIsNotAConflict() {
        move(0, monday, new TimeSlot(LocalTime.of(18, 30), LocalTime.of(20, 30)));

        assertThat(statusOf(currentRequest())).isEqualTo("PENDING");
    }

    @Test
    void aConflictKeepsAPendingPreviousRequestIntact() {
        createWord(otherModerator, monday.plusDays(1), SLOT);
        UUID previous = currentRequest();

        assertThatThrownBy(() -> move(0, monday.plusDays(1), LATER_SLOT)).isInstanceOf(RoomOccupied.class);

        assertThat(currentRequest()).isEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("PENDING");
        assertThat(count("booking_request")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select event_date from event where id = ?", LocalDate.class,
                word.event().id().value())).isEqualTo(monday);
    }

    @Test
    void aConflictKeepsAnApprovedPreviousRequestIntact() {
        createWord(otherModerator, monday.plusDays(1), SLOT);
        UUID previous = currentRequest();
        jdbc.update("update booking_request set status = 'APPROVED' where id = ?", previous);

        assertThatThrownBy(() -> move(0, monday.plusDays(1), LATER_SLOT)).isInstanceOf(RoomOccupied.class);

        assertThat(statusOf(previous)).isEqualTo("APPROVED");
        assertThat(count("booking")).isEqualTo(2);
    }

    @Test
    void aRoomOccupiedRaisedWhileSavingTheEventRollsBackTheReplacement() {
        UUID previous = currentRequest();
        doThrow(new RoomOccupied(java.util.List.of())).when(events).save(any());

        assertThatThrownBy(() -> move(0, monday, LATER_SLOT)).isInstanceOf(RoomOccupied.class);

        assertThat(statusOf(previous)).isEqualTo("PENDING");
        assertThat(count("booking_request")).isEqualTo(1);
        assertThat(currentRequest()).isEqualTo(previous);
    }

    @Test
    void aStaleVersionChangesNothing() {
        UUID previous = currentRequest();

        assertThatThrownBy(() -> move(7, monday, LATER_SLOT)).isInstanceOf(ConcurrentModification.class);

        assertThat(statusOf(previous)).isEqualTo("PENDING");
        assertThat(count("booking_request")).isEqualTo(1);
    }

    @Test
    void theEventVersionAdvancesOnEveryEdit() {
        move(0, monday, LATER_SLOT);
        move(1, monday, SLOT);

        assertThat(jdbc.queryForObject("select version from event", Long.class)).isEqualTo(2L);
    }
}
