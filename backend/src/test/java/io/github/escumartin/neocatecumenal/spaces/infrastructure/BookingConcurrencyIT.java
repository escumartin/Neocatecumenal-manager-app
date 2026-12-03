package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class BookingConcurrencyIT {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(600000);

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

    @MockitoSpyBean
    private BookingRequestRepository requests;

    private Community communityA;
    private Community communityB;
    private String administrator;
    private String moderatorA;
    private String moderatorB;
    private String moderatorC;
    private String registered;
    private String roomId;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("truncate booking_status_change, booking, booking_request, room, identity_login_pair_throttle, "
                + "identity_login_ip_throttle, identity_session, identity_user, identity_community cascade");
        communityA = communities.save(new Community(new CommunityId(UUID.randomUUID()), new CommunityNumber(1)));
        communityB = communities.save(new Community(new CommunityId(UUID.randomUUID()), new CommunityNumber(2)));
        administrator = bearerFor(UserRole.ADMINISTRATOR, communityA);
        moderatorA = bearerFor(UserRole.MODERATOR, communityA);
        moderatorB = bearerFor(UserRole.MODERATOR, communityB);
        moderatorC = bearerFor(UserRole.MODERATOR, communityA);
        registered = bearerFor(UserRole.REGISTERED, communityA);
        roomId = createRoom("Main hall");
    }

    private String bearerFor(UserRole role, Community community) {
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), role, community.id(),
                new PasswordHash("{argon2}hash"), false, new PrivacyConsent("v1", Instant.now())));
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(user.id(), issued.hash(), Instant.now()));
        return "Bearer " + issued.token();
    }

    private String createRoom(String name) throws Exception {
        String body = mockMvc.perform(asJson(post("/api/rooms"), administrator, "{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private MockHttpServletRequestBuilder asJson(MockHttpServletRequestBuilder builder, String bearer, String body) {
        return builder.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static String tomorrow() {
        return LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(1).toString();
    }

    private String requestJson(String room, String date, String start, String end) {
        return "{\"roomId\":\"" + room + "\",\"date\":\"" + date + "\",\"startTime\":\"" + start
                + "\",\"endTime\":\"" + end + "\",\"reason\":\"Private reason\"}";
    }

    private int submit(String bearer, String body) throws Exception {
        return mockMvc.perform(asJson(post("/api/booking-requests"), bearer, body)).andReturn().getResponse()
                .getStatus();
    }

    private List<Integer> submitSimultaneously(List<String> bearers, String body) throws Exception {
        CyclicBarrier start = new CyclicBarrier(bearers.size());
        ExecutorService executor = Executors.newFixedThreadPool(bearers.size());
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String bearer : bearers) {
                results.add(executor.submit(() -> {
                    start.await();
                    return submit(bearer, body);
                }));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
            return statuses;
        } finally {
            executor.shutdownNow();
        }
    }

    private long deadlocks() {
        jdbc.execute("select pg_stat_force_next_flush()");
        jdbc.execute("select pg_stat_clear_snapshot()");
        Long count = jdbc.queryForObject(
                "select deadlocks from pg_stat_database where datname = current_database()", Long.class);
        return count == null ? 0 : count;
    }

    private void clearBookings() {
        jdbc.execute("truncate booking_status_change, booking, booking_request cascade");
    }

    @Test
    void twoSimultaneousRequestsForTheSameSlotLeaveOneActiveBooking() throws Exception {
        String body = requestJson(roomId, tomorrow(), "18:00", "20:00");

        List<Integer> statuses = submitSimultaneously(List.of(moderatorA, moderatorB), body);

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("select count(*) from booking where status in ('PENDING', 'APPROVED')",
                Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from booking_request", Integer.class)).isEqualTo(1);
    }

    @Test
    void repeatedRacesForTheSameSlotNeverDeadlock() throws Exception {
        long before = deadlocks();
        String body = requestJson(roomId, tomorrow(), "18:00", "20:00");

        for (int round = 0; round < 15; round++) {
            clearBookings();
            List<Integer> statuses = submitSimultaneously(List.of(moderatorA, moderatorB, moderatorC), body);
            assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409);
        }

        assertThat(deadlocks()).as("deadlocks detected by PostgreSQL (40P01)").isEqualTo(before);
    }

    @Test
    void requestsThatBothPassTheConflictCheckAreSerializedWithoutDeadlock() throws Exception {
        doReturn(List.of()).when(requests).findConflicts(any(), any(), any());
        long before = deadlocks();
        String body = requestJson(roomId, tomorrow(), "18:00", "20:00");

        for (int round = 0; round < 15; round++) {
            clearBookings();
            List<Integer> statuses = submitSimultaneously(List.of(moderatorA, moderatorB, moderatorC), body);
            assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409);
        }

        assertThat(deadlocks()).as("deadlocks detected by PostgreSQL (40P01)").isEqualTo(before);
    }

    @Test
    void theLoserOfTheRaceGetsRoomOccupied() throws Exception {
        String body = requestJson(roomId, tomorrow(), "18:00", "20:00");
        mockMvc.perform(asJson(post("/api/booking-requests"), moderatorA, body)).andReturn();

        String problem = mockMvc.perform(asJson(post("/api/booking-requests"), moderatorB, body)).andReturn()
                .getResponse().getContentAsString();

        assertThat((String) JsonPath.read(problem, "$.code")).isEqualTo("ROOM_OCCUPIED");
    }
}
