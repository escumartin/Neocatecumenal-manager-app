package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class EventsWriteControllerTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private CommunityRepository communities;

    @Autowired
    private SessionRepository sessions;

    @Autowired
    private SessionTokenIssuer tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private AgendaWebFixture fixture;
    private LocalDate monday;
    private String eventId;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new AgendaWebFixture(mockMvc, users, communities, sessions, tokens, jdbc);
        fixture.reset();
        monday = AgendaWebFixture.monday();
        eventId = fixture.createWord(fixture.moderatorA, monday, "18:00", "20:00");
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(appender);
    }

    private ResultActions create(String bearer, String json) throws Exception {
        return mockMvc.perform(fixture.asJson(post("/api/events"), bearer, json));
    }

    private ResultActions update(String bearer, String id, String query, String json) throws Exception {
        return mockMvc.perform(fixture.asJson(put("/api/events/" + id + query), bearer, json));
    }

    private ResultActions remove(String bearer, String id, String query) throws Exception {
        return mockMvc.perform(delete("/api/events/" + id + query).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private String word(LocalDate date) {
        return fixture.wordJson("Palabra", fixture.roomId, date, "18:00", "20:00", "Psalm 1");
    }

    private String edit(long version, LocalDate date, String start, String end, String readings) {
        return fixture.updateJson(version, "Palabra", fixture.roomId, date, start, end, readings);
    }

    private void assertInvalid(ResultActions result, String field, String code) throws Exception {
        result.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    @Test
    void aWordOnASaturdayIsRejectedWithTheDayCode() throws Exception {
        int events = fixture.count("event");

        assertInvalid(create(fixture.moderatorA, word(AgendaWebFixture.saturday())), "date", "DAY_NOT_ALLOWED");
        assertThat(fixture.count("event")).isEqualTo(events);
    }

    @Test
    void aWordWithAnotherTitleIsRejectedWithTheTitleCode() throws Exception {
        assertInvalid(create(fixture.moderatorA, fixture.wordJson("Misa", fixture.roomId, monday.plusDays(1),
                "18:00", "20:00", "Psalm 1")), "title", "TITLE_NOT_ALLOWED");
    }

    @Test
    void aWordWithoutReadingsIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + monday.plusDays(1)
                + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\"}"), "readings", "REQUIRED");
    }

    @Test
    void aWordWithDataOfAnotherTypeIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + monday.plusDays(1)
                + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\",\"readings\":\"Psalm 1\",\"body\":\"Bring\"}"),
                "body", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWordWithoutATimeIsRejectedAsRequired() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + monday.plusDays(1) + "\",\"readings\":\"Psalm 1\"}"),
                "startTime", "REQUIRED");
    }

    @Test
    void readingsOfOneThousandAndOneCharactersAreTooLong() throws Exception {
        assertInvalid(create(fixture.moderatorA, fixture.wordJson("Palabra", fixture.roomId, monday.plusDays(1),
                "18:00", "20:00", "x".repeat(1001))), "readings", "TOO_LONG");
    }

    @Test
    void aModeratorEditsTheTextsOfTheirWordKeepingTheBooking() throws Exception {
        String requestId = jdbc.queryForObject("select booking_request_id from event", UUID.class).toString();

        update(fixture.moderatorA, eventId, "", fixture.updateJson(0, "Penitencial", fixture.roomId, monday, "18:00",
                "20:00", "Psalm 51"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Penitencial"))
                .andExpect(jsonPath("$.readings").value("Psalm 51"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"))
                .andExpect(jsonPath("$.bookingRequestId").value(requestId))
                .andExpect(jsonPath("$.canManage").value(true));
        assertThat(fixture.count("booking_request")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("PENDING");
    }

    @Test
    void changingTheSlotReplacesTheBookingWithANewPendingRequest() throws Exception {
        String oldRequest = jdbc.queryForObject("select booking_request_id from event", UUID.class).toString();

        update(fixture.moderatorA, eventId, "", edit(0, monday, "19:00", "21:00", "Psalm 1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value("19:00"))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"));
        String newRequest = jdbc.queryForObject("select booking_request_id from event", UUID.class).toString();
        assertThat(newRequest).isNotEqualTo(oldRequest);
        assertThat(jdbc.queryForObject("select status from booking_request where id = ?::uuid", String.class,
                oldRequest)).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("select status from booking_request where id = ?::uuid", String.class,
                newRequest)).isEqualTo("PENDING");
    }

    @Test
    void aConflictingSlotAnswersRoomOccupiedAndChangesNothing() throws Exception {
        fixture.createWord(fixture.moderatorB, monday.plusDays(1), "18:00", "20:00");
        String oldRequest = jdbc.queryForObject("select booking_request_id from event where id = ?::uuid",
                UUID.class, eventId).toString();

        update(fixture.moderatorA, eventId, "", edit(0, monday.plusDays(1), "19:00", "21:00", "Psalm 51"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_OCCUPIED"))
                .andExpect(jsonPath("$.conflicts", hasSize(1)))
                .andExpect(jsonPath("$.conflicts[0].date").value(monday.plusDays(1).toString()))
                .andExpect(jsonPath("$.conflicts[0].startTime").value("18:00"));
        assertThat(jdbc.queryForObject("select event_date from event where id = ?::uuid", LocalDate.class, eventId))
                .isEqualTo(monday);
        assertThat(jdbc.queryForObject("select readings from event where id = ?::uuid", String.class, eventId))
                .isEqualTo("Psalm 1");
        assertThat(jdbc.queryForObject("select status from booking_request where id = ?::uuid", String.class,
                oldRequest)).isEqualTo("PENDING");
        assertThat(fixture.count("booking_request")).isEqualTo(2);
    }

    @Test
    void theSecondEditWithTheSameVersionIsAConcurrentModification() throws Exception {
        update(fixture.moderatorA, eventId, "", edit(0, monday, "18:00", "20:00", "Psalm 51"))
                .andExpect(status().isOk());

        update(fixture.moderatorA, eventId, "", edit(0, monday, "18:00", "20:00", "Psalm 52"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        assertThat(jdbc.queryForObject("select readings from event", String.class)).isEqualTo("Psalm 51");
    }

    @Test
    void movingTheWordToASaturdayIsRejected() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "",
                edit(0, AgendaWebFixture.saturday(), "18:00", "20:00", "Psalm 1")), "date", "DAY_NOT_ALLOWED");
    }

    @Test
    void anEditWithAnotherTitleIsRejected() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "", fixture.updateJson(0, "Misa", fixture.roomId, monday,
                "18:00", "20:00", "Psalm 1")), "title", "TITLE_NOT_ALLOWED");
    }

    @Test
    void anEditWithoutADateIsRejectedAsRequired() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "", "{\"version\":0,\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"readings\":\"Psalm 1\"}"), "date", "REQUIRED");
    }

    @Test
    void anEditWithDataOfAnotherTypeIsRejected() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "", "{\"version\":0,\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + monday + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\","
                + "\"readings\":\"Psalm 1\",\"price\":\"15.00\"}"), "price", "FIELD_NOT_ALLOWED");
    }

    @Test
    void anEventThatAlreadyStartedCannotBeEdited() throws Exception {
        UUID started = UUID.randomUUID();
        jdbc.update("insert into event (id, community_id, type, title, event_date, start_time, end_time, room_id, "
                + "readings, created_at, version) values (?, ?, 'WORD', 'Palabra', current_date - 7, '18:00'::time, "
                + "'20:00'::time, ?, 'Psalm 1', now(), 0)", started, fixture.communityA.id().value(),
                UUID.fromString(fixture.roomId));

        update(fixture.moderatorA, started.toString(), "", edit(0, monday, "18:00", "20:00", "Psalm 2"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_ALREADY_STARTED"));
    }

    @Test
    void theSeriesScopeIsRejectedForAnEventWithoutSeries() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "?scope=SERIES",
                edit(0, monday, "18:00", "20:00", "Psalm 51")), "scope", "RECURRENCE_NOT_ALLOWED");
        assertInvalid(remove(fixture.moderatorA, eventId, "?scope=SERIES"), "scope", "RECURRENCE_NOT_ALLOWED");
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void aModeratorOfAnotherCommunityCannotEditOrDeleteTheEvent() throws Exception {
        update(fixture.moderatorB, eventId, "", edit(0, monday, "18:00", "20:00", "Psalm 51"))
                .andExpect(status().isNotFound());
        remove(fixture.moderatorB, eventId, "").andExpect(status().isNotFound());
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void aRegisteredUserOfTheCommunityCannotEditOrDeleteTheEvent() throws Exception {
        update(fixture.registeredA, eventId, "", edit(0, monday, "18:00", "20:00", "Psalm 51"))
                .andExpect(status().isForbidden());
        remove(fixture.registeredA, eventId, "").andExpect(status().isForbidden());
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void anAdministratorEditsAnyEvent() throws Exception {
        update(fixture.administrator, eventId, "", edit(0, monday, "18:00", "20:00", "Psalm 51"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readings").value("Psalm 51"));
    }

    @Test
    void editingAnUnknownEventIsNotFound() throws Exception {
        update(fixture.administrator, UUID.randomUUID().toString(), "", edit(0, monday, "18:00", "20:00", "Psalm 1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void editingWithoutASessionIsUnauthorized() throws Exception {
        mockMvc.perform(put("/api/events/" + eventId).contentType("application/json")
                .content(edit(0, monday, "18:00", "20:00", "Psalm 1"))).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingTheWordCancelsItsRequestAndFreesTheSlot() throws Exception {
        remove(fixture.moderatorA, eventId, "").andExpect(status().isNoContent());

        assertThat(fixture.count("event")).isZero();
        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("CANCELLED");
        create(fixture.moderatorB, word(monday)).andExpect(status().isCreated());
    }

    @Test
    void anAdministratorDeletesAnyEvent() throws Exception {
        remove(fixture.administrator, eventId, "").andExpect(status().isNoContent());

        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void deletingAnUnknownEventIsNotFound() throws Exception {
        remove(fixture.administrator, UUID.randomUUID().toString(), "").andExpect(status().isNotFound());
    }

    @Test
    void deletingWithoutASessionIsUnauthorized() throws Exception {
        mockMvc.perform(delete("/api/events/" + eventId)).andExpect(status().isUnauthorized());
    }

    @Test
    void createEditAndDeleteLogNeitherTitlesNorReadings() throws Exception {
        appender.list.clear();
        String id = JsonPathReader.id(create(fixture.moderatorA, fixture.wordJson("Penitencial", fixture.roomId,
                monday.plusDays(1), "18:00", "20:00", "Secret readings")).andExpect(status().isCreated()));
        update(fixture.moderatorA, id, "", fixture.updateJson(0, "Penitencial", fixture.roomId, monday.plusDays(1),
                "18:00", "20:00", "Secret readings two")).andExpect(status().isOk());
        update(fixture.moderatorA, id, "", fixture.updateJson(0, "Penitencial", fixture.roomId, monday.plusDays(1),
                "18:00", "20:00", "Secret readings three")).andExpect(status().isConflict());
        remove(fixture.moderatorA, id, "").andExpect(status().isNoContent());

        assertThat(appender.list).isNotEmpty();
        assertThat(appender.list).allSatisfy(logged -> {
            String text = logged.getFormattedMessage() + logged.getKeyValuePairs();
            assertThat(text).doesNotContain("Secret readings").doesNotContain("Penitencial");
        });
    }

    @Test
    void readingsWithANulCharacterAreRejectedAsInvalidFormat() throws Exception {
        int events = fixture.count("event");

        assertInvalid(create(fixture.moderatorA, fixture.wordJson("Palabra", fixture.roomId, monday.plusDays(1),
                "18:00", "20:00", "Psalm\\u00001")), "readings", "INVALID_FORMAT");
        assertThat(fixture.count("event")).isEqualTo(events);
    }

    @Test
    void anEditWithReadingsWithANulCharacterIsRejectedAsInvalidFormat() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "", edit(0, monday, "18:00", "20:00", "Psalm\\u00001")),
                "readings", "INVALID_FORMAT");
    }

    @Test
    void aWordWithAnEndDateIsRejectedAsAFieldNotAllowed() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + monday.plusDays(1) + "\",\"endDate\":\""
                + monday.plusDays(2) + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\","
                + "\"readings\":\"Psalm 1\"}"), "endDate", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWordEditWithAnEndDateAndTimesIsRejectedAsAnEndDateNotAllowed() throws Exception {
        assertInvalid(update(fixture.moderatorA, eventId, "", "{\"version\":0,\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + monday + "\",\"endDate\":\"" + monday.plusDays(1)
                + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\",\"readings\":\"Psalm 1\"}"), "endDate",
                "FIELD_NOT_ALLOWED");
    }

    @Test
    void aTitleWithAFormatCharacterIsRejectedAsInvalidFormat() throws Exception {
        assertInvalid(create(fixture.moderatorA, fixture.wordJson("Pala\\u200bbra", fixture.roomId,
                monday.plusDays(1), "18:00", "20:00", "Psalm 1")), "title", "INVALID_FORMAT");
    }

    @Test
    void aSeriesEditNeedsOnlyTheVersionAndTheTitleAndKeepsTheReadings() throws Exception {
        String series = "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\"" + fixture.roomId
                + "\",\"date\":\"" + monday.plusDays(14) + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\","
                + "\"readings\":\"Psalm 1\",\"recurrence\":{\"until\":\"" + monday.plusDays(28) + "\"}}";
        String first = com.jayway.jsonpath.JsonPath.read(create(fixture.moderatorA, series)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

        update(fixture.moderatorA, first, "?scope=SERIES", "{\"version\":0,\"title\":\"Penitencial\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Penitencial"))
                .andExpect(jsonPath("$.readings").value("Psalm 1"));
        assertThat(jdbc.queryForList("select title || ' ' || readings from event where title = 'Penitencial'",
                String.class)).containsExactly("Penitencial Psalm 1", "Penitencial Psalm 1", "Penitencial Psalm 1");
    }
}
