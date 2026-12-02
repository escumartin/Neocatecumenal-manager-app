package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
import java.time.YearMonth;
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
class ConvivenceControllerTest {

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
    private LocalDate sunday;
    private LocalDate anotherSundayOfTheMonth;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new AgendaWebFixture(mockMvc, users, communities, sessions, tokens, jdbc);
        fixture.reset();
        saturday = AgendaWebFixture.saturday();
        sunday = saturday.plusDays(1);
        anotherSundayOfTheMonth = YearMonth.from(sunday.plusDays(7)).equals(YearMonth.from(sunday))
                ? sunday.plusDays(7) : sunday.minusDays(7);
    }

    private String oneDay(LocalDate date, String place, String body, String price) {
        return "{\"type\":\"CONVIVENCE\",\"title\":\"Convivence\"," + place + "\"date\":\"" + date
                + "\",\"startTime\":\"10:00\",\"endTime\":\"18:00\"" + fields(body, price) + "}";
    }

    private String weekend(String place, String body, String price) {
        return "{\"type\":\"CONVIVENCE\",\"title\":\"Convivence\"," + place + "\"date\":\"" + saturday
                + "\",\"endDate\":\"" + sunday + "\"" + fields(body, price) + "}";
    }

    private static String fields(String body, String price) {
        return (body == null ? "" : ",\"body\":\"" + body + "\"") + (price == null ? "" : ",\"price\":\"" + price
                + "\"");
    }

    private static String venue(String id) {
        return "\"venueId\":\"" + id + "\",";
    }

    private static String room(String id) {
        return "\"roomId\":\"" + id + "\",";
    }

    private ResultActions create(String bearer, String json) throws Exception {
        return mockMvc.perform(fixture.asJson(post("/api/events"), bearer, json));
    }

    private String created(String bearer, String json) throws Exception {
        String body = create(bearer, json).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void assertInvalid(ResultActions result, String field, String code) throws Exception {
        result.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    @Test
    void aModeratorCreatesAOneDayConvivenceAndARegisteredSeesItsPrice() throws Exception {
        String id = created(fixture.moderatorA, oneDay(sunday, "", "Bring food", "15.00"));

        mockMvc.perform(get("/api/events/" + id).header(HttpHeaders.AUTHORIZATION, fixture.registeredA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONVIVENCE"))
                .andExpect(jsonPath("$.price").value("15.00"))
                .andExpect(jsonPath("$.body").value("Bring food"))
                .andExpect(jsonPath("$.canManage").value(false));
    }

    @Test
    void aWeekendConvivenceInARestaurantIsConfirmedWithoutApproval() throws Exception {
        create(fixture.moderatorA, weekend(venue(fixture.restaurantId), "Bring food", "15.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.endDate").value(sunday.toString()))
                .andExpect(jsonPath("$.bookingStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.place.kind").value("RESTAURANT"))
                .andExpect(jsonPath("$.place.id").value(fixture.restaurantId));
    }

    @Test
    void aOneDayConvivenceInARoomWaitsForApproval() throws Exception {
        create(fixture.moderatorA, oneDay(sunday, room(fixture.roomId), "Bring food", "0"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingStatus").value("PENDING"))
                .andExpect(jsonPath("$.price").value("0.00"));
    }

    @Test
    void aNegativePriceIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(sunday, "", "Bring food", "-1")), "price", "PRICE_INVALID");
    }

    @Test
    void aPriceWithThreeDecimalsIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(sunday, "", "Bring food", "15.005")), "price",
                "PRICE_INVALID");
    }

    @Test
    void anEmptyBodyIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(sunday, "", "", "15.00")), "body", "REQUIRED");
    }

    @Test
    void aMissingBodyIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(sunday, "", null, "15.00")), "body", "REQUIRED");
    }

    @Test
    void aMissingPriceIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(sunday, "", "Bring food", null)), "price", "REQUIRED");
    }

    @Test
    void aSecondConvivenceInTheMonthIsRejectedWithTheExistingOne() throws Exception {
        String existing = created(fixture.moderatorA, oneDay(sunday, "", "Bring food", "15.00"));

        create(fixture.moderatorA, oneDay(anotherSundayOfTheMonth, "", "Bring food", "15.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONVIVENCE_MONTH_TAKEN"))
                .andExpect(jsonPath("$.existingEventId").value(existing));
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void anotherCommunityMayHaveItsOwnConvivenceThatMonth() throws Exception {
        created(fixture.moderatorA, oneDay(sunday, "", "Bring food", "15.00"));

        create(fixture.moderatorB, oneDay(sunday, "", "Bring food", "10.00")).andExpect(status().isCreated());
    }

    @Test
    void aWeekendWithARoomIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(room(fixture.roomId), "Bring food", "15.00")), "place",
                "PLACE_NOT_ALLOWED");
    }

    @Test
    void sendingARoomAndAVenueAtTheSameTimeIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA,
                weekend(room(fixture.roomId) + venue(fixture.restaurantId), "Bring food", "15.00")), "place",
                "PLACE_NOT_ALLOWED");
        assertThat(fixture.count("event")).isZero();
    }

    @Test
    void aWeekendWithoutAPlaceIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend("", "Bring food", "15.00")), "place", "PLACE_REQUIRED");
    }

    @Test
    void aSaturdayConvivenceOfOneDayIsRejected() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(saturday, "", "Bring food", "15.00")), "date",
                "DAY_NOT_ALLOWED");
    }

    @Test
    void aWordWithAPriceIsRejectedAsAFieldOfAnotherType() throws Exception {
        assertInvalid(create(fixture.moderatorA, "{\"type\":\"WORD\",\"title\":\"Palabra\",\"roomId\":\""
                + fixture.roomId + "\",\"date\":\"" + AgendaWebFixture.monday().plusDays(1)
                + "\",\"startTime\":\"18:00\",\"endTime\":\"20:00\",\"readings\":\"Psalm 1\",\"price\":\"1.00\"}"),
                "price", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWeekendOverDaysTakenInTheVenueAnswersVenueOccupiedWithTheDays() throws Exception {
        created(fixture.moderatorB, weekend(venue(fixture.restaurantId), "Bring food", "15.00"));

        create(fixture.moderatorA, weekend(venue(fixture.restaurantId), "Bring food", "15.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_OCCUPIED"))
                .andExpect(jsonPath("$.occupiedDays", contains(saturday.toString(), sunday.toString())));
        assertThat(fixture.count("event")).isEqualTo(1);
    }

    @Test
    void anUnknownVenueIsNotFound() throws Exception {
        create(fixture.moderatorA, weekend(venue(java.util.UUID.randomUUID().toString()), "Bring food", "15.00"))
                .andExpect(status().isNotFound());
    }

    @Test
    void editingTheConvivenceIntoATakenMonthIsRejected() throws Exception {
        created(fixture.moderatorA, oneDay(sunday, "", "Bring food", "15.00"));
        LocalDate otherMonth = sunday.plusMonths(1).withDayOfMonth(1)
                .with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY));
        String second = created(fixture.moderatorA, oneDay(otherMonth, "", "Bring food", "15.00"));

        mockMvc.perform(fixture.asJson(put("/api/events/" + second), fixture.moderatorA,
                "{\"version\":0,\"title\":\"Convivence\",\"date\":\"" + anotherSundayOfTheMonth
                        + "\",\"startTime\":\"10:00\",\"endTime\":\"18:00\",\"body\":\"Bring food\","
                        + "\"price\":\"15.00\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONVIVENCE_MONTH_TAKEN"));
    }

    @Test
    void editingThePriceOfTheOnlyConvivenceOfTheMonthIsAllowed() throws Exception {
        String id = created(fixture.moderatorA, oneDay(sunday, "", "Bring food", "15.00"));

        mockMvc.perform(fixture.asJson(put("/api/events/" + id), fixture.moderatorA,
                "{\"version\":0,\"title\":\"Convivence\",\"date\":\"" + sunday
                        + "\",\"startTime\":\"10:00\",\"endTime\":\"18:00\",\"body\":\"Bring drinks\","
                        + "\"price\":\"20.00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value("20.00"))
                .andExpect(jsonPath("$.body").value("Bring drinks"));
    }

    @Test
    void aBodyWithANulCharacterIsRejectedAsInvalidFormat() throws Exception {
        assertInvalid(create(fixture.moderatorA, oneDay(sunday, "", "Bring\\u0000food", "15.00")), "body",
                "INVALID_FORMAT");
    }

    @Test
    void aWeekendConvivenceWithAStartTimeIsRejectedAsAFieldNotAllowed() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(venue(fixture.restaurantId), "Bring food", "15.00")
                .replace("}", ",\"startTime\":\"10:00\"}")), "startTime", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWeekendConvivenceWithAnEndTimeIsRejectedAsAFieldNotAllowed() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(venue(fixture.restaurantId), "Bring food", "15.00")
                .replace("}", ",\"endTime\":\"18:00\"}")), "endTime", "FIELD_NOT_ALLOWED");
    }

    @Test
    void aWeekendConvivenceStartingOnAnotherDayNamesTheDateField() throws Exception {
        assertInvalid(create(fixture.moderatorA, weekend(venue(fixture.restaurantId), "Bring food", "15.00")
                .replace(saturday.toString(), saturday.minusDays(1).toString())), "date", "DAY_NOT_ALLOWED");
    }
}
