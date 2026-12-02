package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class EventsQueryControllerTest {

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
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);

    @BeforeEach
    void setUp() throws Exception {
        fixture = new AgendaWebFixture(mockMvc, users, communities, sessions, tokens, jdbc);
        fixture.reset();
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(appender);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder listAs(String bearer,
            String query) {
        return get("/api/events" + query).header(HttpHeaders.AUTHORIZATION, bearer);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder getAs(String bearer,
            String id) {
        return get("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, bearer);
    }

    @Test
    void aRegisteredUserSeesOnlyTheEventsOfTheirCommunityOrderedByDate() throws Exception {
        LocalDate monday = AgendaWebFixture.monday();
        String wednesday = fixture.createWord(fixture.moderatorA, monday.plusDays(2), "18:00", "20:00");
        String firstOfA = fixture.createWord(fixture.moderatorA, monday, "18:00", "20:00");
        fixture.createWord(fixture.moderatorB, monday.plusDays(1), "18:00", "20:00");

        mockMvc.perform(listAs(fixture.registeredA, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[*].id", contains(firstOfA, wednesday)))
                .andExpect(jsonPath("$.items[0].canManage").value(false))
                .andExpect(jsonPath("$.items[0].communityId").value(fixture.communityA.id().value().toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void aRegisteredUserSeesAnEucharistThatIncludesTheirCommunityAndNotOthers() throws Exception {
        UUID shared = fixture.insertEucharist(fixture.communityB.id(), fixture.communityA.id(),
                fixture.communityB.id());
        fixture.insertEucharist(fixture.communityB.id(), fixture.communityB.id());

        mockMvc.perform(listAs(fixture.registeredA, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(shared.toString()))
                .andExpect(jsonPath("$.items[0].type").value("EUCHARIST"))
                .andExpect(jsonPath("$.items[0].communityId").value(fixture.communityB.id().value().toString()))
                .andExpect(jsonPath("$.items[0].participantCommunityIds", hasSize(2)))
                .andExpect(jsonPath("$.items[0].canManage").value(false))
                .andExpect(jsonPath("$.items[0].bookingStatus").doesNotExist());
    }

    @Test
    void aModeratorManagesTheEucharistsTheirCommunityTakesPartIn() throws Exception {
        fixture.insertEucharist(fixture.communityB.id(), fixture.communityA.id(), fixture.communityB.id());

        mockMvc.perform(listAs(fixture.moderatorA, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].canManage").value(true));
    }

    @Test
    void aModeratorDoesNotSeeTheEventsOfAnotherCommunity() throws Exception {
        fixture.createWord(fixture.moderatorA, AgendaWebFixture.monday(), "18:00", "20:00");

        mockMvc.perform(listAs(fixture.moderatorB, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void anAdministratorMustChooseACommunity() throws Exception {
        mockMvc.perform(listAs(fixture.administrator, ""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMUNITY_REQUIRED"));
    }

    @Test
    void anAdministratorSeesTheChosenCommunity() throws Exception {
        String ofB = fixture.createWord(fixture.moderatorB, AgendaWebFixture.monday(), "18:00", "20:00");
        fixture.createWord(fixture.moderatorA, AgendaWebFixture.monday().plusDays(1), "18:00", "20:00");

        mockMvc.perform(listAs(fixture.administrator, "?communityId=" + fixture.communityB.id().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(ofB)))
                .andExpect(jsonPath("$.items[0].canManage").value(true));
    }

    @Test
    void aRegisteredUserAskingForAnotherCommunityIsForbidden() throws Exception {
        mockMvc.perform(listAs(fixture.registeredA, "?communityId=" + fixture.communityB.id().value()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void theListIsPaginated() throws Exception {
        LocalDate monday = AgendaWebFixture.monday();
        fixture.createWord(fixture.moderatorA, monday, "18:00", "20:00");
        String second = fixture.createWord(fixture.moderatorA, monday.plusDays(1), "18:00", "20:00");
        fixture.createWord(fixture.moderatorA, monday.plusDays(2), "18:00", "20:00");

        mockMvc.perform(listAs(fixture.registeredA, "?page=1&size=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(second)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalItems").value(3));
    }

    @Test
    void theListWithoutASessionIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
    }

    @Test
    void aRegisteredUserGetsTheEventWithItsPlaceBookingStatusAndNoManagement() throws Exception {
        String id = fixture.createWord(fixture.moderatorA, AgendaWebFixture.monday(), "18:00", "20:00");

        mockMvc.perform(getAs(fixture.registeredA, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"))
                .andExpect(jsonPath("$.bookingCommunityId").value(fixture.communityA.id().value().toString()))
                .andExpect(jsonPath("$.place.kind").value("ROOM"))
                .andExpect(jsonPath("$.place.id").value(fixture.roomId))
                .andExpect(jsonPath("$.place.name").value("Main hall"))
                .andExpect(jsonPath("$.roomId").value(fixture.roomId))
                .andExpect(jsonPath("$.readings").value("Psalm 1"))
                .andExpect(jsonPath("$.participantCommunityIds[0]")
                        .value(fixture.communityA.id().value().toString()))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.canManage").value(false));
    }

    @Test
    void aModeratorGetsTheEventWithManagementAndTheRejectionReason() throws Exception {
        String id = fixture.createWord(fixture.moderatorA, AgendaWebFixture.monday(), "18:00", "20:00");
        String requestId = jdbc.queryForObject("select booking_request_id from event", UUID.class).toString();
        mockMvc.perform(fixture.asJson(post("/api/booking-requests/" + requestId + "/rejection"),
                fixture.administrator, "{\"reason\":\"Room under repair\"}")).andExpect(status().isOk());

        mockMvc.perform(getAs(fixture.moderatorA, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("REJECTED"))
                .andExpect(jsonPath("$.bookingRejectionReason").value("Room under repair"))
                .andExpect(jsonPath("$.canManage").value(true));
    }

    @Test
    void aRegisteredUserGetsNotFoundForAnEventOfAnotherCommunity() throws Exception {
        String id = fixture.createWord(fixture.moderatorB, AgendaWebFixture.monday(), "18:00", "20:00");

        mockMvc.perform(getAs(fixture.registeredA, id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void aRegisteredUserGetsAnEucharistThatIncludesTheirCommunity() throws Exception {
        UUID id = fixture.insertEucharist(fixture.communityB.id(), fixture.communityA.id(), fixture.communityB.id());

        mockMvc.perform(getAs(fixture.registeredA, id.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("EUCHARIST"))
                .andExpect(jsonPath("$.place").doesNotExist())
                .andExpect(jsonPath("$.bookingStatus").doesNotExist());
    }

    @Test
    void anUnknownEventIsNotFound() throws Exception {
        mockMvc.perform(getAs(fixture.administrator, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void anEventWhoseBookingWasPurgedIsStillReturnedWithoutBookingStatus() throws Exception {
        String id = fixture.createWord(fixture.moderatorA, AgendaWebFixture.monday(), "18:00", "20:00");
        jdbc.execute("truncate booking_status_change, booking, booking_request cascade");

        mockMvc.perform(getAs(fixture.moderatorA, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").doesNotExist())
                .andExpect(jsonPath("$.place").doesNotExist());
    }

    @Test
    void queriesLogNeitherTitlesNorReadings() throws Exception {
        String id = fixture.createWord(fixture.moderatorA, AgendaWebFixture.monday(), "18:00", "20:00");
        appender.list.clear();

        mockMvc.perform(listAs(fixture.registeredA, "")).andExpect(status().isOk());
        mockMvc.perform(getAs(fixture.registeredA, id)).andExpect(status().isOk());
        mockMvc.perform(getAs(fixture.registeredB, id)).andExpect(status().isNotFound());

        assertThat(appender.list).isNotEmpty();
        assertThat(appender.list).allSatisfy(logged -> {
            String text = logged.getFormattedMessage() + logged.getKeyValuePairs();
            assertThat(text).doesNotContain("Psalm 1").doesNotContain("Palabra");
        });
    }

    @Test
    void aPageBeyondTheLimitIsRejectedAsInvalid() throws Exception {
        mockMvc.perform(listAs(fixture.registeredA, "?page=2147483647"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("page"));
    }

    @Test
    void theLastAllowedPageIsAnEmptyList() throws Exception {
        mockMvc.perform(listAs(fixture.registeredA, "?page=10000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }
}
