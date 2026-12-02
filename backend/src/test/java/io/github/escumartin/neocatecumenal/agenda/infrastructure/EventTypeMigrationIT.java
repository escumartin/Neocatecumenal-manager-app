package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static io.github.escumartin.neocatecumenal.FlywayTestSupport.assertSqlState;
import static io.github.escumartin.neocatecumenal.FlywayTestSupport.migratedTemplate;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class EventTypeMigrationIT {

    private static final String CHECK_VIOLATION = "23514";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String UNIQUE_VIOLATION = "23505";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        jdbc = migratedTemplate(POSTGRES);
    }

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate event cascade");
    }

    private UUID insert(String columns, String values, Object... args) {
        UUID id = UUID.randomUUID();
        Object[] all = new Object[args.length + 3];
        all[0] = id;
        all[1] = UUID.randomUUID();
        all[2] = UUID.randomUUID();
        System.arraycopy(args, 0, all, 3, args.length);
        jdbc.update("insert into event (id, community_id, created_by, created_at, event_date, title, " + columns
                + ") values (?, ?, ?, now(), '2030-05-10'::date, 'Title', " + values + ")", all);
        return id;
    }

    private UUID insertRoomEvent(String type) {
        return insert("type, room_id, booking_request_id, start_time, end_time",
                "'" + type + "', ?, ?, '19:00'::time, '20:00'::time", UUID.randomUUID(), UUID.randomUUID());
    }

    private UUID insertPlacelessEvent(String type, String extraColumns, String extraValues, Object... args) {
        return insert("type" + extraColumns, "'" + type + "'" + extraValues, args);
    }

    @Test
    void storesTheFourEventTypes() {
        insertRoomEvent("WORD");
        insertRoomEvent("CONVIVENCE");
        insertPlacelessEvent("EUCHARIST", "", "");
        insertPlacelessEvent("PASSAGE", ", end_date, venue_id, venue_kind", ", '2030-05-12'::date, ?, 'HOTEL'",
                UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(distinct type) from event", Integer.class)).isEqualTo(4);
    }

    @Test
    void rejectsAnUnknownEventType() {
        assertSqlState(() -> insertPlacelessEvent("PARTY", "", ""), CHECK_VIOLATION);
    }

    @Test
    void admitsEventsWithoutRoomBookingRequestOrTimes() {
        insertPlacelessEvent("EUCHARIST", "", "");

        assertThat(jdbc.queryForObject(
                "select count(*) from event where room_id is null and booking_request_id is null and start_time is null"
                        + " and end_time is null", Integer.class)).isEqualTo(1);
    }

    @Test
    void rejectsOnlyOneOfStartAndEndTime() {
        assertSqlState(() -> insertPlacelessEvent("WORD", ", start_time", ", '19:00'::time"), CHECK_VIOLATION);
        assertSqlState(() -> insertPlacelessEvent("WORD", ", end_time", ", '19:00'::time"), CHECK_VIOLATION);
    }

    @Test
    void rejectsAnEndDateThatIsNotAfterTheEventDate() {
        assertSqlState(() -> insertPlacelessEvent("PASSAGE", ", end_date", ", '2030-05-10'::date"), CHECK_VIOLATION);
        assertSqlState(() -> insertPlacelessEvent("PASSAGE", ", end_date", ", '2030-05-09'::date"), CHECK_VIOLATION);
    }

    @Test
    void acceptsAnEndDateAfterTheEventDate() {
        insertPlacelessEvent("PASSAGE", ", end_date", ", '2030-05-12'::date");

        assertThat(jdbc.queryForObject("select count(*) from event where end_date is not null", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void rejectsAnEventWithBothARoomAndAVenue() {
        assertSqlState(() -> insertPlacelessEvent("EUCHARIST", ", room_id, venue_id, venue_kind",
                ", ?, ?, 'HOTEL'", UUID.randomUUID(), UUID.randomUUID()), CHECK_VIOLATION);
    }

    @Test
    void rejectsAnUnknownVenueKind() {
        assertSqlState(() -> insertPlacelessEvent("EUCHARIST", ", venue_id, venue_kind", ", ?, 'CAMPSITE'",
                UUID.randomUUID()), CHECK_VIOLATION);
    }

    @Test
    void rejectsANegativePriceAndAcceptsZero() {
        assertSqlState(() -> insertPlacelessEvent("CONVIVENCE", ", price", ", -0.01"), CHECK_VIOLATION);
        insertPlacelessEvent("CONVIVENCE", ", price", ", 0");

        assertThat(jdbc.queryForObject("select count(*) from event where price = 0", Integer.class)).isEqualTo(1);
    }

    @Test
    void storesAPriceWithTwoDecimals() {
        UUID id = insertPlacelessEvent("CONVIVENCE", ", price", ", 99999.99");

        assertThat(jdbc.queryForObject("select price::text from event where id = ?", String.class, id))
                .isEqualTo("99999.99");
    }

    @Test
    void versionDefaultsToZero() {
        UUID id = insertPlacelessEvent("EUCHARIST", "", "");

        assertThat(jdbc.queryForObject("select version from event where id = ?", Long.class, id)).isZero();
    }

    @Test
    void storesReadingsBodyAndSeries() {
        UUID id = insertPlacelessEvent("WORD", ", readings, body, series_id", ", ?, ?, ?", "r".repeat(1000),
                "b".repeat(2000), UUID.randomUUID());

        assertThat(jdbc.queryForObject("select length(readings) + length(body) from event where id = ?",
                Integer.class, id)).isEqualTo(3000);
    }

    @Test
    void severalEventsMayShareABookingRequestForASeries() {
        UUID request = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        insert("type, room_id, booking_request_id, booking_id, series_id, start_time, end_time",
                "'WORD', ?, ?, ?, ?, '19:00'::time, '20:00'::time", room, request, UUID.randomUUID(),
                UUID.randomUUID());
        insert("type, room_id, booking_request_id, booking_id, series_id, start_time, end_time",
                "'WORD', ?, ?, ?, ?, '19:00'::time, '20:00'::time", room, request, UUID.randomUUID(),
                UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from event", Integer.class)).isEqualTo(2);
    }

    @Test
    void storesParticipantsOfAnEvent() {
        UUID event = insertPlacelessEvent("EUCHARIST", "", "");
        jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)", event, UUID.randomUUID());
        jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)", event, UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from event_participant where event_id = ?", Integer.class,
                event)).isEqualTo(2);
    }

    @Test
    void rejectsTheSameParticipantTwiceInAnEvent() {
        UUID event = insertPlacelessEvent("EUCHARIST", "", "");
        UUID community = UUID.randomUUID();
        jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)", event, community);

        assertSqlState(() -> jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)",
                event, community), UNIQUE_VIOLATION);
    }

    @Test
    void rejectsAParticipantOfAnUnknownEvent() {
        assertSqlState(() -> jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)",
                UUID.randomUUID(), UUID.randomUUID()), FOREIGN_KEY_VIOLATION);
    }

    @Test
    void deletingAnEventDeletesItsParticipants() {
        UUID event = insertPlacelessEvent("EUCHARIST", "", "");
        jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)", event, UUID.randomUUID());

        jdbc.update("delete from event where id = ?", event);

        assertThat(jdbc.queryForObject("select count(*) from event_participant", Integer.class)).isZero();
    }

    @Test
    void readsLegacyRowsWithoutBodyPriceOrWeekdayRules() {
        insertRoomEvent("CONVIVENCE");
        jdbc.update("update event set event_date = '2030-05-11'::date where type = 'CONVIVENCE'");
        insertRoomEvent("WORD");
        jdbc.update("update event set event_date = '2030-05-11'::date where type = 'WORD'");

        assertThat(jdbc.queryForObject(
                "select count(*) from event where body is null and price is null and readings is null",
                Integer.class)).isEqualTo(2);
    }

    @Test
    void acceptsAnInsertWithThePreviousSchemaColumnsOnly() {
        insert("type, room_id, booking_request_id, start_time, end_time",
                "'WORD', ?, ?, '19:00'::time, '20:00'::time", UUID.randomUUID(), UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from event", Integer.class)).isEqualTo(1);
    }
}
