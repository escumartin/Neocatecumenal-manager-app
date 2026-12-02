package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.GetEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.ListUpcomingEvents;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.time.DayOfWeek;
import java.time.LocalDate;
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
class EventLegacyRowsIT {

    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private ListUpcomingEvents listUpcomingEvents;

    @Autowired
    private GetEvent getEvent;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, COMMUNITY);
    private final LocalDate sunday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(10)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, booking_status_change, booking, booking_request, room cascade");
    }

    private UUID insertLegacyConvivence() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into event (id, community_id, type, title, event_date, start_time, end_time, room_id, "
                + "booking_request_id, created_at) values (?, ?, 'CONVIVENCE', 'Day trip', ?, '09:00'::time, "
                + "'18:00'::time, ?, ?, now())", id, COMMUNITY.value(), sunday, UUID.randomUUID(), UUID.randomUUID());
        return id;
    }

    private UUID insertLegacyWordOnSaturday() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into event (id, community_id, type, title, event_date, start_time, end_time, room_id, "
                + "booking_request_id, created_at) values (?, ?, 'WORD', 'Palabra', ?, '18:00'::time, "
                + "'20:00'::time, ?, ?, now())", id, COMMUNITY.value(), sunday.minusDays(1), UUID.randomUUID(),
                UUID.randomUUID());
        return id;
    }

    @Test
    void aLegacyConvivenceWithoutBodyOrPriceIsReadAsItIs() {
        UUID id = insertLegacyConvivence();

        EventDetails details = getEvent.get(administrator, new EventId(id));

        assertThat(details.event().type()).isEqualTo(EventType.CONVIVENCE);
        assertThat(details.event().content()).isInstanceOfSatisfying(ConvivenceContent.class, content -> {
            assertThat(content.body()).isNull();
            assertThat(content.price()).isNull();
        });
        assertThat(details.event().version()).isZero();
    }

    @Test
    void aLegacyWordOnASaturdayWithoutReadingsIsReadAsItIs() {
        UUID id = insertLegacyWordOnSaturday();

        EventDetails details = getEvent.get(administrator, new EventId(id));

        assertThat(details.event().schedule().firstDate().getDayOfWeek()).isEqualTo(DayOfWeek.SATURDAY);
        assertThat(details.event().content()).isInstanceOfSatisfying(WordContent.class,
                content -> assertThat(content.readings()).isNull());
    }

    @Test
    void legacyEventsAreListedWithoutFailingAndWithoutBooking() {
        UUID convivence = insertLegacyConvivence();
        UUID word = insertLegacyWordOnSaturday();

        var page = listUpcomingEvents.list(administrator, COMMUNITY, 0, 50);

        assertThat(page.items()).extracting(details -> details.event().id().value())
                .containsExactly(word, convivence);
        assertThat(page.items()).allSatisfy(details -> assertThat(details.booking()).isEmpty());
    }
}
