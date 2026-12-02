package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.GetEvent;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Price;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class AgendaLogsTest {

    private static final String TITLE_SENTINEL = "Zzyzx title sentinel";
    private static final String BODY_SENTINEL = "Plugh body sentinel";
    private static final String READINGS_SENTINEL = "Xyzzy readings sentinel";
    private static final String VENUE_SENTINEL = "Quux venue sentinel";
    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private EditEvent editEvent;

    @Autowired
    private DeleteEvent deleteEvent;

    @Autowired
    private GetEvent getEvent;

    @Autowired
    private JdbcTemplate jdbc;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Actor moderatorA = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, A);
    private final Actor moderatorB = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, B);
    private final LocalDate saturday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));

    private Logger rootLogger;
    private Logger applicationLogger;
    private Level previousApplicationLevel;
    private VenueId restaurant;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        int number = 1;
        for (CommunityId community : new CommunityId[] {A, B}) {
            jdbc.update("insert into identity_community (id, number, active) values (?, ?, true) "
                    + "on conflict (id) do nothing", community.value(), number++);
        }
        restaurant = new VenueId(UUID.randomUUID());
        jdbc.update("insert into venue (id, kind, name, active, version, created_at) "
                + "values (?, 'RESTAURANT', ?, true, 0, now())", restaurant.value(), VENUE_SENTINEL);
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        applicationLogger = (Logger) LoggerFactory.getLogger("io.github.escumartin.neocatecumenal");
        previousApplicationLevel = applicationLogger.getLevel();
        applicationLogger.setLevel(Level.TRACE);
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(appender);
        appender.stop();
        applicationLogger.setLevel(previousApplicationLevel);
    }

    private String everythingLogged() {
        List<String> lines = new ArrayList<>();
        for (ILoggingEvent event : new ArrayList<>(appender.list)) {
            lines.add(event.getFormattedMessage());
            lines.add(String.valueOf(event.getKeyValuePairs()));
            lines.add(String.valueOf(event.getArgumentArray() == null ? "" : List.of(event.getArgumentArray())));
            lines.add(String.valueOf(event.getThrowableProxy() == null ? "" : event.getThrowableProxy().getMessage()));
        }
        return String.join("\n", lines);
    }

    private EventContentFields content() {
        return new EventContentFields(null, new ConvivenceBody(BODY_SENTINEL), new Price(new BigDecimal("15.00")),
                null);
    }

    private EventSchedule weekend(int weeksAhead) {
        return new EventSchedule.FullDays(saturday.plusWeeks(weeksAhead), saturday.plusWeeks(weeksAhead).plusDays(1));
    }

    private EventDetails createWeekend(Actor actor, int weeksAhead) {
        return createEvent.create(actor, null, EventType.CONVIVENCE, new EventTitle(TITLE_SENTINEL),
                weekend(weeksAhead), new EventPlace.VenuePlace(restaurant, null), content());
    }

    private void assertNoFreeText() {
        assertThat(everythingLogged())
                .doesNotContain(TITLE_SENTINEL)
                .doesNotContain(BODY_SENTINEL)
                .doesNotContain(READINGS_SENTINEL)
                .doesNotContain(VENUE_SENTINEL);
    }

    @Test
    void creatingAnEventLogsNoFreeText() {
        createWeekend(moderatorA, 0);

        assertNoFreeText();
    }

    @Test
    void creatingAWordWithReadingsLogsNoFreeText() {
        RoomId room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, ?, true, 0, now())",
                room.value(), VENUE_SENTINEL);

        createEvent.create(moderatorA, null, EventType.WORD, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(saturday.plusDays(2), SLOT), new EventPlace.RoomPlace(room),
                new EventContentFields(new Readings(READINGS_SENTINEL), null, null, null));

        assertNoFreeText();
    }

    @Test
    void readingAnEventLogsNoFreeText() {
        EventDetails created = createWeekend(moderatorA, 0);

        getEvent.get(moderatorA, created.event().id());

        assertNoFreeText();
    }

    @Test
    void editingAnEventLogsNoFreeText() {
        EventDetails created = createWeekend(moderatorA, 0);

        editEvent.edit(moderatorA, created.event().id(), new EditEventCommand(0, new EventTitle(TITLE_SENTINEL),
                weekend(1), new EventPlace.VenuePlace(restaurant, null), content()));

        assertNoFreeText();
    }

    @Test
    void deletingAnEventLogsItsIdAndTypeButNoFreeText() {
        EventDetails created = createWeekend(moderatorA, 0);

        deleteEvent.delete(moderatorA, created.event().id(), EditScope.OCCURRENCE);

        assertThat(everythingLogged())
                .contains(created.event().id().value().toString())
                .contains(EventType.CONVIVENCE.name());
        assertNoFreeText();
    }

    @Test
    void aVenueConflictLogsNoFreeText() {
        createWeekend(moderatorA, 0);

        assertThatThrownBy(() -> createWeekend(moderatorB, 0)).isInstanceOf(VenueOccupied.class);

        assertNoFreeText();
    }

    @Test
    void aVenueConflictIsNotLoggedByTheServicesBecauseTheHandlerLogsIt() {
        createWeekend(moderatorA, 0);
        appender.list.clear();

        assertThatThrownBy(() -> createWeekend(moderatorB, 0)).isInstanceOf(VenueOccupied.class);

        assertNothingLoggedAtInfoOrAbove();
    }

    @Test
    void aRoomConflictIsNotLoggedByTheServicesBecauseTheHandlerLogsIt() {
        RoomId room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, ?, true, 0, now())",
                room.value(), VENUE_SENTINEL);
        EventSchedule monday = new EventSchedule.SingleDay(saturday.plusDays(2), SLOT);
        createEvent.create(moderatorA, null, EventType.WORD, new EventTitle("Palabra"), monday,
                new EventPlace.RoomPlace(room), new EventContentFields(new Readings(READINGS_SENTINEL), null, null,
                        null));
        appender.list.clear();

        assertThatThrownBy(() -> createEvent.create(moderatorB, null, EventType.WORD, new EventTitle("Palabra"),
                monday, new EventPlace.RoomPlace(room), new EventContentFields(new Readings(READINGS_SENTINEL),
                        null, null, null))).isInstanceOf(RoomOccupied.class);

        assertNothingLoggedAtInfoOrAbove();
    }

    private void assertNothingLoggedAtInfoOrAbove() {
        assertThat(new ArrayList<>(appender.list))
                .filteredOn(event -> event.getLoggerName().startsWith("io.github.escumartin"))
                .noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.INFO));
    }
}
