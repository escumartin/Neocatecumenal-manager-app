package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.TestUsers;
import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.IssuedSessionToken;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.AccessId;
import io.github.escumartin.neocatecumenal.identity.domain.Community;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityId;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.identity.domain.DisplayName;
import io.github.escumartin.neocatecumenal.identity.domain.PasswordHash;
import io.github.escumartin.neocatecumenal.identity.domain.PrivacyConsent;
import io.github.escumartin.neocatecumenal.identity.domain.Session;
import io.github.escumartin.neocatecumenal.identity.domain.User;
import io.github.escumartin.neocatecumenal.identity.domain.UserId;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class VenuesControllerTest {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(700000);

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

    private Community community;
    private String administrator;
    private String moderator;
    private String registered;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate booking_status_change, booking, booking_request, room, venue_booking, venue, identity_login_pair_throttle, "
                + "identity_login_ip_throttle, identity_session, identity_user, identity_community cascade");
        community = communities.save(new Community(new CommunityId(UUID.randomUUID()), new CommunityNumber(1)));
        administrator = bearerFor(UserRole.ADMINISTRATOR);
        moderator = bearerFor(UserRole.MODERATOR);
        registered = bearerFor(UserRole.REGISTERED);
    }

    private String bearerFor(UserRole role) {
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), role, community.id(),
                new PasswordHash("{argon2}hash"), false, new PrivacyConsent("v1", Instant.now())));
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(user.id(), issued.hash(), Instant.now()));
        return "Bearer " + issued.token();
    }

    private static String nameJson(String name) {
        return "{\"name\":\"" + name + "\"}";
    }

    private static String venueJson(String kind, String name) {
        return "{\"kind\":\"" + kind + "\",\"name\":\"" + name + "\"}";
    }

    private MockHttpServletRequestBuilder asJson(MockHttpServletRequestBuilder builder, String bearer, String body) {
        return builder.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String createVenue(String kind, String name) throws Exception {
        String body = mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson(kind, name)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void deactivateVenue(String id) throws Exception {
        mockMvc.perform(post("/api/venues/" + id + "/deactivation").header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(status().isNoContent());
    }

    private void venueBooking(String venueId, String first, String last, String status) {
        jdbc.update("insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status, "
                + "version, created_at) values (?, ?::uuid, ?, ?, ?::date, ?::date, ?, 0, now())",
                UUID.randomUUID(), venueId, community.id().value(), UUID.randomUUID(), first, last, status);
    }

    @Test
    void administratorCreatesAHotelAndARestaurant() throws Exception {
        String body = mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("HOTEL", "Sea view")))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/venues/")))
                .andExpect(jsonPath("$.kind").value("HOTEL"))
                .andExpect(jsonPath("$.name").value("Sea view"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("RESTAURANT", "Old mill")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("RESTAURANT"));

        String id = JsonPath.read(body, "$.id");
        assertThat(jdbc.queryForObject("select kind from venue where id = ?::uuid", String.class, id))
                .isEqualTo("HOTEL");
    }

    @Test
    void listReturnsOnlyActiveVenuesToAnyAuthenticatedUser() throws Exception {
        createVenue("HOTEL", "Sea view");
        deactivateVenue(createVenue("RESTAURANT", "Old mill"));

        for (String bearer : new String[] {administrator, moderator, registered}) {
            mockMvc.perform(get("/api/venues").header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].name").value("Sea view"));
        }
    }

    @Test
    void listWithoutAuthenticationIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/venues"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createWithARepeatedNameOfTheSameKindIgnoringCaseIsAConflict() throws Exception {
        createVenue("HOTEL", "Sea view");

        mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("HOTEL", "SEA VIEW")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VENUE_NAME_TAKEN"));
        assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isEqualTo(1);
    }

    @Test
    void createAllowsTheSameNameInAnotherKind() throws Exception {
        createVenue("HOTEL", "Sea view");

        mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("RESTAURANT", "Sea view")))
                .andExpect(status().isCreated());
    }

    @Test
    void createWithAnEmptyOrTooLongNameIsRejected() throws Exception {
        mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("HOTEL", "")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
        mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("HOTEL", "x".repeat(81))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
        assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isZero();
    }

    @Test
    void createWithAnUnknownKindIsRejected() throws Exception {
        mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("CAMPSITE", "Sea view")))
                .andExpect(status().is4xxClientError());
        assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isZero();
    }

    @Test
    void moderatorsAndRegisteredUsersCannotCreateVenues() throws Exception {
        mockMvc.perform(asJson(post("/api/venues"), moderator, venueJson("HOTEL", "Sea view")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(asJson(post("/api/venues"), registered, venueJson("HOTEL", "Sea view")))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isZero();
    }

    @Test
    void administratorRenamesAVenueKeepingItsKind() throws Exception {
        String id = createVenue("HOTEL", "Sea view");

        mockMvc.perform(asJson(put("/api/venues/" + id), administrator, nameJson("Harbour inn")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Harbour inn"))
                .andExpect(jsonPath("$.kind").value("HOTEL"));
    }

    @Test
    void renameToTheNameOfAnotherActiveVenueOfTheSameKindIsAConflict() throws Exception {
        String id = createVenue("HOTEL", "Sea view");
        createVenue("HOTEL", "Harbour inn");

        mockMvc.perform(asJson(put("/api/venues/" + id), administrator, nameJson("harbour inn")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_NAME_TAKEN"));
    }

    @Test
    void renameOfADeactivatedVenueIsAConflict() throws Exception {
        String id = createVenue("HOTEL", "Sea view");
        deactivateVenue(id);

        mockMvc.perform(asJson(put("/api/venues/" + id), administrator, nameJson("Harbour inn")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_INACTIVE"));
    }

    @Test
    void renameOfAnUnknownVenueIsNotFound() throws Exception {
        mockMvc.perform(asJson(put("/api/venues/" + UUID.randomUUID()), administrator, nameJson("Harbour inn")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void moderatorsAndRegisteredUsersCannotRename() throws Exception {
        String id = createVenue("HOTEL", "Sea view");

        mockMvc.perform(asJson(put("/api/venues/" + id), moderator, nameJson("Harbour inn")))
                .andExpect(status().isForbidden());
        mockMvc.perform(asJson(put("/api/venues/" + id), registered, nameJson("Harbour inn")))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorDeactivatesAVenueAndItDisappearsFromTheListButTheRowIsKept() throws Exception {
        String id = createVenue("HOTEL", "Sea view");
        createVenue("RESTAURANT", "Old mill");

        deactivateVenue(id);

        mockMvc.perform(get("/api/venues").header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Old mill"));
        assertThat(jdbc.queryForObject("select active from venue where id = ?::uuid", Boolean.class, id)).isFalse();
    }

    @Test
    void deactivateWithFutureConfirmedBookingsReportsTheCount() throws Exception {
        String id = createVenue("HOTEL", "Sea view");
        venueBooking(id, "2099-01-05", "2099-01-06", "CONFIRMED");
        venueBooking(id, "2099-02-05", "2099-02-06", "CONFIRMED");
        venueBooking(id, "2099-03-05", "2099-03-06", "CANCELLED");

        mockMvc.perform(post("/api/venues/" + id + "/deactivation").header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VENUE_HAS_ACTIVE_BOOKINGS"))
                .andExpect(jsonPath("$.activeBookings").value(2));
        assertThat(jdbc.queryForObject("select active from venue where id = ?::uuid", Boolean.class, id)).isTrue();
    }

    @Test
    void deactivateIgnoresPastBookings() throws Exception {
        String id = createVenue("HOTEL", "Sea view");
        venueBooking(id, "2020-01-05", "2020-01-06", "CONFIRMED");

        deactivateVenue(id);
    }

    @Test
    void deactivateOfAnUnknownOrDeactivatedVenue() throws Exception {
        String id = createVenue("HOTEL", "Sea view");
        deactivateVenue(id);

        mockMvc.perform(post("/api/venues/" + id + "/deactivation").header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_INACTIVE"));
        mockMvc.perform(post("/api/venues/" + UUID.randomUUID() + "/deactivation")
                .header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(status().isNotFound());
    }

    @Test
    void moderatorsAndRegisteredUsersCannotDeactivate() throws Exception {
        String id = createVenue("HOTEL", "Sea view");

        mockMvc.perform(post("/api/venues/" + id + "/deactivation").header(HttpHeaders.AUTHORIZATION, moderator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/venues/" + id + "/deactivation").header(HttpHeaders.AUTHORIZATION, registered))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select active from venue where id = ?::uuid", Boolean.class, id)).isTrue();
    }

    @Test
    void logsDoNotContainTheVenueName() throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            String id = createVenue("HOTEL", "Zzyzx sentinel venue");
            mockMvc.perform(asJson(post("/api/venues"), administrator, venueJson("HOTEL", "zzyzx sentinel venue")));
            mockMvc.perform(asJson(put("/api/venues/" + id), administrator, nameJson("Plugh sentinel venue")));
            deactivateVenue(id);
        } finally {
            root.detachAppender(appender);
        }

        assertThat(appender.list).isNotEmpty();
        assertThat(appender.list).allSatisfy(event -> {
            assertThat(event.getFormattedMessage()).doesNotContainIgnoringCase("sentinel");
            assertThat(event.getKeyValuePairs()).noneMatch(pair -> String.valueOf(pair.value)
                    .toLowerCase().contains("sentinel"));
        });
    }
}
