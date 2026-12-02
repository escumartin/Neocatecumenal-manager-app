package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
class WordSeriesControllerTest {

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

    private AgendaWebFixture fixture;
    private LocalDate first;
    private LocalDate lastOfEight;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new AgendaWebFixture(mockMvc, users, communities, sessions, tokens, jdbc);
        fixture.reset();
        first = AgendaWebFixture.monday();
        lastOfEight = first.plusWeeks(7);
    }

    private String weeklyWord(LocalDate until) {
        return "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\"" + fixture.roomId + "\",\"date\":\"" + first
                + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\",\"readings\":\"Psalm 1\",\"recurrence\":"
                + "{\"until\":\"" + until + "\"}}";
    }

    private ResultActions create(String bearer, String json) throws Exception {
        return mockMvc.perform(fixture.asJson(post("/api/events"), bearer, json));
    }

    private String createdSeries() throws Exception {
        String body = create(fixture.moderatorA, weeklyWord(lastOfEight)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String occurrenceId(int index) {
        return jdbc.queryForObject("select id::text from event order by event_date offset ? limit 1", String.class,
                index);
    }

    private String edit(long version, String title, LocalDate date, String start, String end, String readings) {
        return fixture.updateJson(version, title, fixture.roomId, date, start, end, readings);
    }

    private void assertInvalid(ResultActions result, String field, String code) throws Exception {
        result.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    @Test
    void aWeeklyWordCreatesEightEventsAndASingleSeriesRequestAnsweringTheFirstOccurrence() throws Exception {
        create(fixture.moderatorA, weeklyWord(lastOfEight))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.date").value(first.toString()))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"))
                .andExpect(jsonPath("$.seriesId").isNotEmpty());

        assertThat(fixture.count("event")).isEqualTo(8);
        assertThat(fixture.count("booking_request")).isEqualTo(1);
        assertThat(fixture.count("booking where event_id is not null")).isEqualTo(8);
        assertThat(fixture.count("event where booking_id is not null")).isEqualTo(8);
        assertThat(jdbc.queryForList("select distinct series_id from event", String.class)).hasSize(1);
    }

    @Test
    void everyOccurrenceIsListedAsAnUpcomingEventOfTheCommunity() throws Exception {
        createdSeries();

        mockMvc.perform(get("/api/events?size=50").header(HttpHeaders.AUTHORIZATION, fixture.registeredA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(8))
                .andExpect(jsonPath("$.items[0].date").value(first.toString()))
                .andExpect(jsonPath("$.items[7].date").value(lastOfEight.toString()));
    }

    @Test
    void aConflictOnOneOccurrenceRejectsTheWholeSeriesListingTheDate() throws Exception {
        LocalDate thirdWeek = first.plusWeeks(2);
        create(fixture.moderatorB, "{\"type\":\"WORD\",\"title\":\"Penitencial\",\"roomId\":\"" + fixture.roomId
                + "\",\"date\":\"" + thirdWeek + "\",\"startTime\":\"19:00\",\"endTime\":\"21:00\","
                + "\"readings\":\"Psalm 2\"}").andExpect(status().isCreated());

        create(fixture.moderatorA, weeklyWord(lastOfEight))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_OCCUPIED"))
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].date").value(thirdWeek.toString()))
                .andExpect(jsonPath("$.conflicts[0].startTime").value("19:00"))
                .andExpect(jsonPath("$.conflicts[0].endTime").value("21:00"));
        assertThat(fixture.count("event")).isEqualTo(1);
        assertThat(fixture.count("booking_request")).isEqualTo(1);
    }

    @Test
    void anUntilDateBeforeTheFirstDateIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weeklyWord(first.minusDays(1))), "recurrence.until",
                "RECURRENCE_UNTIL_BEFORE_DATE");
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void anUntilDateMoreThanAYearAwayIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weeklyWord(first.plusYears(1).plusDays(1))), "recurrence.until",
                "RECURRENCE_TOO_LONG");
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void aRecurrenceWithoutUntilDateIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + first + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\","
                + "\"readings\":\"Psalm 1\",\"recurrence\":{}}"), "recurrence.until", "REQUIRED");
    }

    @Test
    void aRecurrenceOnAConvivenceIsRejected() throws Exception {
        LocalDate sunday = AgendaWebFixture.saturday().plusDays(1);
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"CONVIVENCE\",\"title\":\"Convivence\",\"date\":\""
                + sunday + "\",\"startTime\":\"10:00\",\"endTime\":\"18:00\",\"body\":\"Bring food\","
                + "\"price\":\"15.00\",\"recurrence\":{\"until\":\"" + sunday.plusWeeks(3) + "\"}}"), "recurrence",
                "RECURRENCE_NOT_ALLOWED");
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void aRegisteredUserCannotCreateASeries() throws Exception {
        create(fixture.registeredA, weeklyWord(lastOfEight)).andExpect(status().isForbidden());
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void deletingOneOccurrenceLeavesTheOtherSevenAndTheirBookings() throws Exception {
        createdSeries();
        String third = occurrenceId(2);

        mockMvc.perform(delete("/api/events/" + third).header(HttpHeaders.AUTHORIZATION, fixture.moderatorA))
                .andExpect(status().isNoContent());

        assertThat(fixture.count("event")).isEqualTo(7);
        assertThat(fixture.count("booking where status = 'CANCELLED'")).isEqualTo(1);
        assertThat(fixture.count("booking where status = 'PENDING'")).isEqualTo(7);
        assertThat(fixture.count("booking_request where status = 'PENDING'")).isEqualTo(1);
    }

    @Test
    void deletingTheSeriesFromTheFirstOccurrenceRemovesEveryOccurrenceAndCancelsTheRequest() throws Exception {
        createdSeries();

        mockMvc.perform(delete("/api/events/" + occurrenceId(0) + "?scope=SERIES")
                .header(HttpHeaders.AUTHORIZATION, fixture.moderatorA)).andExpect(status().isNoContent());

        assertThat(fixture.count("event")).isZero();
        assertThat(fixture.count("booking_request where status = 'CANCELLED'")).isEqualTo(1);
        assertThat(fixture.count("booking where status = 'CANCELLED'")).isEqualTo(8);
    }

    @Test
    void deletingTheSeriesFromAnOccurrenceKeepsTheEarlierOnesWithTheirBookings() throws Exception {
        createdSeries();

        mockMvc.perform(delete("/api/events/" + occurrenceId(3) + "?scope=SERIES")
                .header(HttpHeaders.AUTHORIZATION, fixture.moderatorA)).andExpect(status().isNoContent());

        assertThat(fixture.count("event")).isEqualTo(3);
        assertThat(fixture.count("booking where status = 'CANCELLED'")).isEqualTo(5);
        assertThat(fixture.count("booking where status = 'PENDING'")).isEqualTo(3);
        assertThat(fixture.count("booking_request where status = 'PENDING'")).isEqualTo(1);
    }

    @Test
    void aModeratorOfAnotherCommunityCannotDeleteTheSeries() throws Exception {
        createdSeries();

        mockMvc.perform(delete("/api/events/" + occurrenceId(0) + "?scope=SERIES")
                .header(HttpHeaders.AUTHORIZATION, fixture.moderatorB)).andExpect(status().isNotFound());
        assertThat(fixture.count("event")).isEqualTo(8);
    }

    @Test
    void editingTheTextsOfTheSeriesChangesThisAndTheLaterOccurrencesOnly() throws Exception {
        createdSeries();
        String second = occurrenceId(1);

        mockMvc.perform(fixture.asJson(put("/api/events/" + second + "?scope=SERIES"), fixture.moderatorA,
                edit(0, "Penitencial", first.plusWeeks(1), "18:00", "20:00", "Psalm 51")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Penitencial"))
                .andExpect(jsonPath("$.readings").value("Psalm 51"));

        assertThat(jdbc.queryForList("select title || ' ' || readings from event order by event_date",
                String.class)).containsExactly("Palabra Psalm 1", "Penitencial Psalm 51", "Penitencial Psalm 51",
                "Penitencial Psalm 51", "Penitencial Psalm 51", "Penitencial Psalm 51", "Penitencial Psalm 51",
                "Penitencial Psalm 51");
        assertThat(fixture.count("booking where status = 'PENDING'")).isEqualTo(8);
    }

    @Test
    void editingTheTextsOfOneOccurrenceLeavesTheOthersUntouched() throws Exception {
        createdSeries();
        String second = occurrenceId(1);

        mockMvc.perform(fixture.asJson(put("/api/events/" + second), fixture.moderatorA,
                edit(0, "Penitencial", first.plusWeeks(1), "18:00", "20:00", "Psalm 51")))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForList("select readings from event where title = 'Palabra'", String.class))
                .hasSize(7).containsOnly("Psalm 1");
        assertThat(jdbc.queryForList("select readings from event where title = 'Penitencial'", String.class))
                .containsExactly("Psalm 51");
    }

    @Test
    void changingTheDateOfASeriesOccurrenceAnswersSeriesScheduleLockedInBothScopes() throws Exception {
        createdSeries();
        String second = occurrenceId(1);
        String moved = edit(0, "Palabra", first.plusWeeks(1).plusDays(1), "18:00", "20:00", "Psalm 1");

        for (String scope : List.of("", "?scope=SERIES")) {
            mockMvc.perform(fixture.asJson(put("/api/events/" + second + scope), fixture.moderatorA, moved))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SERIES_SCHEDULE_LOCKED"));
        }
    }

    @Test
    void changingTheSlotOfTheSeriesAnswersSeriesScheduleLocked() throws Exception {
        createdSeries();

        mockMvc.perform(fixture.asJson(put("/api/events/" + occurrenceId(1) + "?scope=SERIES"), fixture.moderatorA,
                edit(0, "Palabra", first.plusWeeks(1), "19:00", "21:00", "Psalm 1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SERIES_SCHEDULE_LOCKED"));
    }

    @Test
    void changingTheRoomOfTheSeriesAnswersSeriesScheduleLocked() throws Exception {
        createdSeries();
        String otherRoom = fixture.createRoom("Annex");

        mockMvc.perform(fixture.asJson(put("/api/events/" + occurrenceId(1) + "?scope=SERIES"), fixture.moderatorA,
                fixture.updateJson(0, "Palabra", otherRoom, first.plusWeeks(1), "18:00", "20:00", "Psalm 1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SERIES_SCHEDULE_LOCKED"));
    }

    @Test
    void aStaleVersionInASeriesEditAnswersConcurrentModification() throws Exception {
        createdSeries();

        mockMvc.perform(fixture.asJson(put("/api/events/" + occurrenceId(1) + "?scope=SERIES"), fixture.moderatorA,
                edit(4, "Palabra", first.plusWeeks(1), "18:00", "20:00", "Psalm 51")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void aSeriesEditWithAnInvalidTitleIsRejectedAndChangesNothing() throws Exception {
        createdSeries();

        assertInvalid(mockMvc.perform(fixture.asJson(put("/api/events/" + occurrenceId(1) + "?scope=SERIES"),
                fixture.moderatorA, edit(0, "Other", first.plusWeeks(1), "18:00", "20:00", "Psalm 51"))), "title",
                "TITLE_NOT_ALLOWED");
        assertThat(jdbc.queryForList("select distinct readings from event", String.class))
                .containsExactly("Psalm 1");
    }

    @Test
    void aRegisteredUserCannotEditTheSeries() throws Exception {
        createdSeries();

        mockMvc.perform(fixture.asJson(put("/api/events/" + occurrenceId(1) + "?scope=SERIES"),
                fixture.registeredA, edit(0, "Palabra", first.plusWeeks(1), "18:00", "20:00", "Psalm 51")))
                .andExpect(status().isForbidden());
    }

    @Test
    void theSeriesDeletionLeavesNoOccurrenceListedAndTheRoomFreeAgain() throws Exception {
        createdSeries();
        mockMvc.perform(delete("/api/events/" + occurrenceId(0) + "?scope=SERIES")
                .header(HttpHeaders.AUTHORIZATION, fixture.moderatorA)).andExpect(status().isNoContent());

        create(fixture.moderatorB, weeklyWord(lastOfEight)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.date").value(first.toString()));
        mockMvc.perform(get("/api/events?size=50").header(HttpHeaders.AUTHORIZATION, fixture.registeredB))
                .andExpect(jsonPath("$.totalItems").value(8))
                .andExpect(jsonPath("$.items[*].date", contains(first.toString(), first.plusWeeks(1).toString(),
                        first.plusWeeks(2).toString(), first.plusWeeks(3).toString(), first.plusWeeks(4).toString(),
                        first.plusWeeks(5).toString(), first.plusWeeks(6).toString(), lastOfEight.toString())));
    }
}
