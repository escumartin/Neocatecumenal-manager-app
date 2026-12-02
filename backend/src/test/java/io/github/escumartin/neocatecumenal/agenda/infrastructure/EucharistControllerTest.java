package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import java.time.LocalDate;
import java.util.UUID;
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
class EucharistControllerTest {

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
    private LocalDate saturday;
    private String a;
    private String b;
    private String c;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new AgendaWebFixture(mockMvc, users, communities, sessions, tokens, jdbc);
        fixture.reset();
        saturday = AgendaWebFixture.saturday();
        a = fixture.communityA.id().value().toString();
        b = fixture.communityB.id().value().toString();
        c = fixture.communityC.id().value().toString();
    }

    private String ids(String... communityIds) {
        return "[\"" + String.join("\",\"", communityIds) + "\"]";
    }

    private String createJson(String place, String communityId, String participants) {
        return createJson(place, communityId, participants, null);
    }

    private String createJson(String place, String communityId, String participants, String holder) {
        return "{\"type\":\"EUCHARIST\",\"title\":\"Eucharist\"," + (place.isEmpty() ? "" : place + ",")
                + "\"date\":\"" + saturday + "\",\"startTime\":\"19:00\",\"endTime\":\"21:00\","
                + "\"participantCommunityIds\":" + participants
                + (communityId == null ? "" : ",\"communityId\":\"" + communityId + "\"")
                + (holder == null ? "" : ",\"bookingCommunityId\":\"" + holder + "\"") + "}";
    }

    private String updateJson(String participants) {
        return "{\"version\":0,\"title\":\"Eucharist\",\"roomId\":\"" + fixture.roomId + "\",\"date\":\"" + saturday
                + "\",\"startTime\":\"19:00\",\"endTime\":\"21:00\",\"participantCommunityIds\":" + participants + "}";
    }

    private String room() {
        return "\"roomId\":\"" + fixture.roomId + "\"";
    }

    private String createWithRoom(String bearer, String communityId, String participants) throws Exception {
        String body = mockMvc.perform(fixture.asJson(post("/api/events"), bearer,
                createJson(room(), communityId, participants))).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions update(String bearer, String id, String participants) throws Exception {
        return mockMvc.perform(fixture.asJson(put("/api/events/" + id), bearer, updateJson(participants)));
    }

    private ResultActions show(String bearer, String id) throws Exception {
        return mockMvc.perform(get("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private void assertInvalid(ResultActions result, String field, String code) throws Exception {
        result.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    @Test
    void aModeratorCreatesAnEucharistWithTheirCommunityAsHolder() throws Exception {
        mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorA,
                createJson(room(), null, ids(a, b))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("EUCHARIST"))
                .andExpect(jsonPath("$.communityId").value(a))
                .andExpect(jsonPath("$.participantCommunityIds", containsInAnyOrder(a, b)))
                .andExpect(jsonPath("$.bookingCommunityId").value(a))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"));
    }

    @Test
    void anAdministratorChoosesTheHolderAmongThreeCommunities() throws Exception {
        mockMvc.perform(fixture.asJson(post("/api/events"), fixture.administrator,
                createJson(room(), a, ids(a, b, c), b)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.participantCommunityIds", hasSize(3)))
                .andExpect(jsonPath("$.bookingCommunityId").value(b));
    }

    @Test
    void anEucharistInARestaurantIsConfirmedForItsDay() throws Exception {
        mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorA,
                createJson("\"venueId\":\"" + fixture.restaurantId + "\"", null, ids(a, b))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.place.kind").value("RESTAURANT"));
    }

    @Test
    void aSaturdayIsRequiredAndAnotherDayIsRejected() throws Exception {
        assertInvalid(mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorA,
                createJson(room(), null, ids(a)).replace(saturday.toString(), saturday.plusDays(1).toString()))),
                "date", "DAY_NOT_ALLOWED");
    }

    @Test
    void anEucharistWithoutPlaceIsCreatedWithoutBooking() throws Exception {
        mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorB,
                createJson("", null, ids(b, a))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.communityId").value(a))
                .andExpect(jsonPath("$.bookingStatus").doesNotExist());
    }

    @Test
    void aModeratorRemovingTheirOwnCommunityIsRejected() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));

        assertInvalid(update(fixture.moderatorA, id, ids(b)), "participantCommunityIds", "OWN_COMMUNITY_REQUIRED");
    }

    @Test
    void removingEveryCommunityIsRejected() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));

        assertInvalid(update(fixture.administrator, id, "[]"), "participantCommunityIds", "PARTICIPANTS_REQUIRED");
    }

    @Test
    void anAdministratorRemovingTheHolderPassesTheBookingToTheRemainingCommunity() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));

        update(fixture.administrator, id, ids(b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.communityId").value(b))
                .andExpect(jsonPath("$.participantCommunityIds", containsInAnyOrder(b)))
                .andExpect(jsonPath("$.bookingCommunityId").value(b))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"));
    }

    @Test
    void aModeratorAddsAThirdCommunity() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));

        update(fixture.moderatorA, id, ids(a, b, c))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participantCommunityIds", hasSize(3)))
                .andExpect(jsonPath("$.bookingCommunityId").value(a));
    }

    @Test
    void theRegisteredOfARemovedCommunityStopSeeingTheEucharist() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));
        show(fixture.registeredA, id).andExpect(status().isOk());

        update(fixture.administrator, id, ids(b)).andExpect(status().isOk());

        show(fixture.registeredA, id).andExpect(status().isNotFound());
        show(fixture.registeredB, id).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").header(HttpHeaders.AUTHORIZATION, fixture.registeredA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void aModeratorOfAParticipantCommunityDeletesAnEucharistAndItsRoomBookingIsCancelled() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));

        mockMvc.perform(delete("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.moderatorB))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("select status from booking_request", String.class)).isEqualTo("CANCELLED");
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void aModeratorOfAnUninvolvedCommunityDoesNotSeeEditOrDeleteTheEucharist() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));

        show(fixture.moderatorC, id).andExpect(status().isNotFound());
        update(fixture.moderatorC, id, ids(a, b)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.moderatorC))
                .andExpect(status().isNotFound());
    }

    @Test
    void aParticipantModeratorCannotCancelTheHolderRequestThroughTheBookingEndpoint() throws Exception {
        String id = createWithRoom(fixture.moderatorA, null, ids(a, b));
        String requestId = jdbc.queryForObject("select booking_request_id::text from event where id = ?::uuid",
                String.class, id);

        mockMvc.perform(post("/api/booking-requests/" + requestId + "/cancellation")
                .header(HttpHeaders.AUTHORIZATION, fixture.moderatorB)).andExpect(status().isForbidden());
    }

    @Test
    void anUnknownParticipantIsRejected() throws Exception {
        assertInvalid(mockMvc.perform(fixture.asJson(post("/api/events"), fixture.administrator,
                createJson(room(), a, ids(a, java.util.UUID.randomUUID().toString())))),
                "participantCommunityIds", "COMMUNITY_NOT_FOUND");
    }

    @Test
    void aNullParticipantIsRejectedAsInvalidFormat() throws Exception {
        assertInvalid(mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorA,
                createJson(room(), null, "[null,\"" + a + "\"]"))), "participantCommunityIds", "INVALID_FORMAT");
    }

    @Test
    void moreThanFiftyParticipantsAreRejected() throws Exception {
        String[] many = java.util.stream.IntStream.range(0, 51).mapToObj(index -> UUID.randomUUID().toString())
                .toArray(String[]::new);

        assertInvalid(mockMvc.perform(fixture.asJson(post("/api/events"), fixture.administrator,
                createJson(room(), a, ids(many)))), "participantCommunityIds", "TOO_LONG");
    }

    @Test
    void aRepeatedParticipantIsCountedOnce() throws Exception {
        mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorA,
                createJson(room(), null, ids(a, b, b, a))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.participantCommunityIds", hasSize(2)));
    }

    @Test
    void anEucharistWithAnEndDateIsRejectedAsAFieldNotAllowed() throws Exception {
        assertInvalid(mockMvc.perform(fixture.asJson(post("/api/events"), fixture.moderatorA,
                createJson(room(), null, ids(a)).replace("\"startTime\"", "\"endDate\":\""
                        + saturday.plusDays(1) + "\",\"startTime\""))), "endDate", "FIELD_NOT_ALLOWED");
    }
}
