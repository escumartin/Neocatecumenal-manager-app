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
class PassageControllerTest {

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
    private LocalDate friday;
    private LocalDate saturday;
    private LocalDate sunday;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new AgendaWebFixture(mockMvc, users, communities, sessions, tokens, jdbc);
        fixture.reset();
        saturday = AgendaWebFixture.saturday();
        friday = saturday.minusDays(1);
        sunday = saturday.plusDays(1);
    }

    private static String weekend(LocalDate start, LocalDate end, String place, String extra) {
        return "{\"type\":\"PASSAGE\",\"title\":\"Passage\"," + place + "\"date\":\"" + start + "\",\"endDate\":\""
                + end + "\"" + extra + "}";
    }

    private String hotel(String id) {
        return "\"venueId\":\"" + id + "\",";
    }

    private ResultActions create(String bearer, String json) throws Exception {
        return mockMvc.perform(fixture.asJson(post("/api/events"), bearer, json));
    }

    private String created(String bearer, String json) throws Exception {
        String body = create(bearer, json).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions update(String bearer, String id, String json) throws Exception {
        return mockMvc.perform(fixture.asJson(put("/api/events/" + id), bearer, json));
    }

    private void assertInvalid(ResultActions result, String field, String code) throws Exception {
        result.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    @Test
    void aModeratorCreatesAPassageInAHotelAndItIsConfirmedWithoutApproval() throws Exception {
        create(fixture.moderatorA, weekend(friday, sunday, hotel(fixture.hotelId), ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PASSAGE"))
                .andExpect(jsonPath("$.date").value(friday.toString()))
                .andExpect(jsonPath("$.endDate").value(sunday.toString()))
                .andExpect(jsonPath("$.bookingStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.place.kind").value("HOTEL"))
                .andExpect(jsonPath("$.place.id").value(fixture.hotelId));
    }

    @Test
    void aRegisteredUserOfTheCommunitySeesThePassageAsConfirmedWithoutManagement() throws Exception {
        String id = created(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""));

        mockMvc.perform(get("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.registeredA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.canManage").value(false));
    }

    @Test
    void aRegisteredUserCannotCreateAPassage() throws Exception {
        create(fixture.registeredA, weekend(saturday, sunday, hotel(fixture.hotelId), ""))
                .andExpect(status().isForbidden());
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void aHotelTakenOnTheDaysAnswersVenueOccupiedWithThoseDays() throws Exception {
        created(fixture.moderatorB, weekend(saturday, sunday, hotel(fixture.hotelId), ""));

        create(fixture.moderatorA, weekend(friday, sunday, hotel(fixture.hotelId), ""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_OCCUPIED"))
                .andExpect(jsonPath("$.occupiedDays", contains(saturday.toString(), sunday.toString())));
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void aDeactivatedHotelAnswersVenueInactive() throws Exception {
        mockMvc.perform(post("/api/venues/" + fixture.hotelId + "/deactivation")
                .header(HttpHeaders.AUTHORIZATION, fixture.administrator)).andExpect(status().isNoContent());

        create(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_INACTIVE"));
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void anUnknownHotelIsNotFound() throws Exception {
        create(fixture.moderatorA, weekend(saturday, sunday, hotel(UUID.randomUUID().toString()), ""))
                .andExpect(status().isNotFound());
    }

    @Test
    void aPassageStartingOnAnotherDayIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(friday.minusDays(1), sunday, hotel(fixture.hotelId), "")),
                "date", "DAY_NOT_ALLOWED");
    }

    @Test
    void aPassageNotEndingOnTheFollowingSundayIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA,
                weekend(saturday, sunday.plusDays(1), hotel(fixture.hotelId), "")), "endDate", "DAY_NOT_ALLOWED");
    }

    @Test
    void aOneDayPassageIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"PASSAGE\",\"title\":\"Passage\",\"venueId\":\""
                + fixture.hotelId + "\",\"date\":\"" + saturday + "\",\"startTime\":\"10:00\","
                + "\"endTime\":\"12:00\"}"), "startTime", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aPassageWithoutPlaceIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(saturday, sunday, "", "")), "place", "PLACE_REQUIRED");
    }

    @Test
    void aPassageInARoomIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA,
                weekend(saturday, sunday, "\"roomId\":\"" + fixture.roomId + "\",", "")), "place",
                "PLACE_NOT_ALLOWED");
    }

    @Test
    void aPassageInARestaurantIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.restaurantId), "")),
                "place", "PLACE_NOT_ALLOWED");
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void aPassageWithReadingsIsRejectedAsAFieldOfAnotherType() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId),
                ",\"readings\":\"Psalm 1\"")), "readings", "FIELD_NOT_ALLOWED");
    }

    @Test
    void deletingAPassageAnswersNoContentAndFreesTheHotel() throws Exception {
        String id = created(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""));

        mockMvc.perform(delete("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.moderatorA))
                .andExpect(status().isNoContent());

        create(fixture.moderatorB, weekend(saturday, sunday, hotel(fixture.hotelId), ""))
                .andExpect(status().isCreated());
    }

    @Test
    void aModeratorOfAnotherCommunityCannotDeleteAPassage() throws Exception {
        String id = created(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""));

        mockMvc.perform(delete("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.moderatorB))
                .andExpect(status().isNotFound());
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void movingAPassageToAFreeWeekendKeepsItConfirmed() throws Exception {
        String id = created(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""));

        update(fixture.moderatorA, id, "{\"version\":0,\"title\":\"Passage\",\"venueId\":\"" + fixture.hotelId
                + "\",\"date\":\"" + saturday.plusWeeks(1) + "\",\"endDate\":\"" + sunday.plusWeeks(1) + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(saturday.plusWeeks(1).toString()))
                .andExpect(jsonPath("$.bookingStatus").value("CONFIRMED"));
    }

    @Test
    void movingAPassageToTakenDaysAnswersVenueOccupiedAndChangesNothing() throws Exception {
        String id = created(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""));
        created(fixture.moderatorB, weekend(saturday.plusWeeks(1), sunday.plusWeeks(1), hotel(fixture.hotelId), ""));

        update(fixture.moderatorA, id, "{\"version\":0,\"title\":\"Passage\",\"venueId\":\"" + fixture.hotelId
                + "\",\"date\":\"" + saturday.plusWeeks(1) + "\",\"endDate\":\"" + sunday.plusWeeks(1) + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_OCCUPIED"))
                .andExpect(jsonPath("$.occupiedDays", contains(saturday.plusWeeks(1).toString(),
                        sunday.plusWeeks(1).toString())));
        mockMvc.perform(get("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.moderatorA))
                .andExpect(jsonPath("$.date").value(saturday.toString()));
    }

    @Test
    void aPassageWithATimeIsRejectedAsAFieldNotAllowed() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId),
                ",\"startTime\":\"10:00\"")), "startTime", "FIELD_NOT_ALLOWED");
        assertInvalid(create(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId),
                ",\"endTime\":\"12:00\"")), "endTime", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aPassageEditWithATimeIsRejectedAsAFieldNotAllowed() throws Exception {
        String id = created(fixture.moderatorA, weekend(saturday, sunday, hotel(fixture.hotelId), ""));

        assertInvalid(update(fixture.moderatorA, id, "{\"version\":0,\"title\":\"Passage\",\"venueId\":\""
                + fixture.hotelId + "\",\"date\":\"" + saturday + "\",\"endDate\":\"" + sunday
                + "\",\"startTime\":\"10:00\"}"), "startTime", "FIELD_NOT_ALLOWED");
    }
}
