package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static io.github.escumartin.neocatecumenal.FlywayTestSupport.assertSqlState;
import static io.github.escumartin.neocatecumenal.FlywayTestSupport.migratedTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class VenueSchemaMigrationIT {

    private static final String EXCLUSION_VIOLATION = "23P01";
    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static JdbcTemplate jdbc;

    private UUID room;

    @BeforeAll
    static void migrate() {
        jdbc = migratedTemplate(POSTGRES);
    }

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate venue_booking, venue, booking_status_change, booking, booking_request, room cascade");
        room = insertRoom("Main hall");
    }

    private UUID insertRoom(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, ?, true, 0, now())", id,
                name);
        return id;
    }

    private UUID insertVenue(String kind, String name, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into venue (id, kind, name, active, version, created_at) values (?, ?, ?, ?, 0, now())",
                id, kind, name, active);
        return id;
    }

    private UUID insertVenueBooking(UUID venueId, String first, String last, String status, UUID eventId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status,
                    version, created_at)
                values (?, ?, ?, ?, ?::date, ?::date, ?, 0, now())
                """, id, venueId, UUID.randomUUID(), eventId, first, last, status);
        return id;
    }

    private UUID insertRequest(String status, UUID eventId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into booking_request (id, room_id, community_id, requested_by, event_id, reason, first_date,
                    last_date, start_time, end_time, status, version, created_at)
                values (?, ?, ?, ?, ?, 'Meeting', '2030-05-10'::date, '2030-05-10'::date, '19:00'::time,
                    '20:00'::time, ?, 0, now())
                """, id, room, UUID.randomUUID(), UUID.randomUUID(), eventId, status);
        return id;
    }

    private UUID insertBooking(UUID requestId, String status, UUID eventId) {
        return insertBooking(requestId, status, eventId, "2030-05-10");
    }

    private UUID insertBooking(UUID requestId, String status, UUID eventId, String date) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into booking (id, booking_request_id, room_id, booking_date, start_time, end_time, status,
                    event_id)
                values (?, ?, ?, ?::date, '19:00'::time, '20:00'::time, ?, ?)
                """, id, requestId, room, date, status, eventId);
        return id;
    }

    @Test
    void storesHotelsAndRestaurants() {
        insertVenue("HOTEL", "Sea view", true);
        insertVenue("RESTAURANT", "Sea view", true);

        assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isEqualTo(2);
    }

    @Test
    void rejectsAnUnknownVenueKind() {
        assertSqlState(() -> insertVenue("CAMPSITE", "Sea view", true), CHECK_VIOLATION);
    }

    @Test
    void rejectsTwoActiveVenuesOfTheSameKindWithTheSameNameIgnoringCase() {
        insertVenue("HOTEL", "Sea view", true);

        assertSqlState(() -> insertVenue("HOTEL", "SEA VIEW", true), UNIQUE_VIOLATION);
    }

    @Test
    void allowsTheSameNameAfterDeactivationOrInAnotherKind() {
        insertVenue("HOTEL", "Sea view", false);
        insertVenue("HOTEL", "Sea view", true);
        insertVenue("RESTAURANT", "Sea view", true);

        assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isEqualTo(3);
    }

    @Test
    void rejectsAVenueBookingWhoseLastDateIsBeforeItsFirstDate() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);

        assertThatThrownBy(
                () -> insertVenueBooking(venue, "2030-05-11", "2030-05-10", "CONFIRMED", UUID.randomUUID()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void rejectsAnUnknownVenueBookingStatus() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);

        assertSqlState(() -> insertVenueBooking(venue, "2030-05-10", "2030-05-10", "PENDING", UUID.randomUUID()),
                CHECK_VIOLATION);
    }

    @Test
    void generatesTheInclusiveDayPeriod() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);
        UUID booking = insertVenueBooking(venue, "2030-05-10", "2030-05-12", "CONFIRMED", UUID.randomUUID());

        String period = jdbc.queryForObject("select period::text from venue_booking where id = ?", String.class,
                booking);

        assertThat(period).isEqualTo("[2030-05-10,2030-05-13)");
    }

    @Test
    void rejectsTwoConfirmedBookingsOverlappingOnTheSameVenue() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);
        insertVenueBooking(venue, "2030-05-10", "2030-05-12", "CONFIRMED", UUID.randomUUID());

        assertSqlState(() -> insertVenueBooking(venue, "2030-05-12", "2030-05-13", "CONFIRMED", UUID.randomUUID()),
                EXCLUSION_VIOLATION);
    }

    @Test
    void acceptsContiguousConfirmedBookingsOnTheSameVenue() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);
        insertVenueBooking(venue, "2030-05-10", "2030-05-12", "CONFIRMED", UUID.randomUUID());
        insertVenueBooking(venue, "2030-05-13", "2030-05-14", "CONFIRMED", UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from venue_booking", Integer.class)).isEqualTo(2);
    }

    @Test
    void acceptsOverlappingBookingsOnDifferentVenues() {
        insertVenueBooking(insertVenue("HOTEL", "Sea view", true), "2030-05-10", "2030-05-12", "CONFIRMED",
                UUID.randomUUID());
        insertVenueBooking(insertVenue("RESTAURANT", "Old mill", true), "2030-05-10", "2030-05-12", "CONFIRMED",
                UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from venue_booking", Integer.class)).isEqualTo(2);
    }

    @Test
    void admitsACancelledBookingOverlappingAConfirmedOne() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);
        insertVenueBooking(venue, "2030-05-10", "2030-05-12", "CONFIRMED", UUID.randomUUID());
        insertVenueBooking(venue, "2030-05-11", "2030-05-11", "CANCELLED", UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from venue_booking", Integer.class)).isEqualTo(2);
    }

    @Test
    void rejectsTwoConfirmedVenueBookingsForTheSameEvent() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);
        UUID event = UUID.randomUUID();
        insertVenueBooking(venue, "2030-05-10", "2030-05-10", "CONFIRMED", event);

        assertSqlState(() -> insertVenueBooking(venue, "2030-06-10", "2030-06-10", "CONFIRMED", event),
                UNIQUE_VIOLATION);
    }

    @Test
    void admitsACancelledAndAConfirmedVenueBookingForTheSameEvent() {
        UUID venue = insertVenue("HOTEL", "Sea view", true);
        UUID event = UUID.randomUUID();
        insertVenueBooking(venue, "2030-05-10", "2030-05-10", "CANCELLED", event);
        insertVenueBooking(venue, "2030-06-10", "2030-06-10", "CONFIRMED", event);

        assertThat(jdbc.queryForObject("select count(*) from venue_booking", Integer.class)).isEqualTo(2);
    }

    @Test
    void roomBookingsHaveNoEventByDefault() {
        UUID request = insertRequest("PENDING", null);
        UUID booking = insertBooking(request, "PENDING", null);

        UUID eventId = jdbc.queryForObject("select event_id from booking where id = ?", UUID.class, booking);

        assertThat(eventId).isNull();
    }

    @Test
    void rejectsTwoActiveRoomBookingsForTheSameEvent() {
        UUID event = UUID.randomUUID();
        UUID request = insertRequest("APPROVED", null);
        insertBooking(request, "APPROVED", event);

        assertSqlState(() -> insertBooking(insertRequest("APPROVED", null), "PENDING", event, "2030-05-11"),
                UNIQUE_VIOLATION);
    }

    @Test
    void admitsManyRoomBookingsWithoutEvent() {
        insertBooking(insertRequest("APPROVED", null), "APPROVED", null);
        insertBooking(insertRequest("PENDING", null), "PENDING", null, "2030-05-11");

        assertThat(jdbc.queryForObject("select count(*) from booking", Integer.class)).isEqualTo(2);
    }

    @Test
    void admitsManyCancelledRequestsOfTheSameEventButOnlyOneActive() {
        UUID event = UUID.randomUUID();
        insertRequest("CANCELLED", event);
        insertRequest("REJECTED", event);
        insertRequest("PENDING", event);

        assertSqlState(() -> insertRequest("APPROVED", event), UNIQUE_VIOLATION);
    }

    @Test
    void doesNotKeepTheFullUniqueConstraintOnTheRequestEvent() {
        Integer constraints = jdbc.queryForObject(
                "select count(*) from pg_constraint where conname = 'booking_request_event_id_key'", Integer.class);

        assertThat(constraints).isZero();
    }

    @Test
    void keepsReadingAndWritingTheModelOfThePreviousBackend() {
        UUID request = insertRequest("PENDING", null);
        jdbc.update("""
                insert into booking (id, booking_request_id, room_id, booking_date, start_time, end_time, status)
                values (?, ?, ?, '2030-05-11'::date, '10:00'::time, '11:00'::time, 'PENDING')
                """, UUID.randomUUID(), request, room);

        assertThat(jdbc.queryForObject("select count(*) from booking where event_id is null", Integer.class))
                .isEqualTo(1);
    }
}
