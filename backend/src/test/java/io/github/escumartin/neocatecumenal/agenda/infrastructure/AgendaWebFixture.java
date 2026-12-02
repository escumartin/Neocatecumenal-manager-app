package io.github.escumartin.neocatecumenal.agenda.infrastructure;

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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

final class AgendaWebFixture {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(600000);

    private final MockMvc mockMvc;
    private final UserRepository users;
    private final CommunityRepository communities;
    private final SessionRepository sessions;
    private final SessionTokenIssuer tokens;
    final JdbcTemplate jdbc;

    Community communityA;
    Community communityB;
    Community communityC;
    String administrator;
    String moderatorA;
    String moderatorB;
    String moderatorC;
    String registeredA;
    String registeredB;
    String roomId;
    String hotelId;
    String restaurantId;

    AgendaWebFixture(MockMvc mockMvc, UserRepository users, CommunityRepository communities,
            SessionRepository sessions, SessionTokenIssuer tokens, JdbcTemplate jdbc) {
        this.mockMvc = mockMvc;
        this.users = users;
        this.communities = communities;
        this.sessions = sessions;
        this.tokens = tokens;
        this.jdbc = jdbc;
    }

    void reset() throws Exception {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room, "
                + "identity_login_pair_throttle, identity_login_ip_throttle, identity_session, identity_user, "
                + "identity_community cascade");
        communityA = communities.save(new Community(new CommunityId(UUID.randomUUID()), new CommunityNumber(1)));
        communityB = communities.save(new Community(new CommunityId(UUID.randomUUID()), new CommunityNumber(2)));
        communityC = communities.save(new Community(new CommunityId(UUID.randomUUID()), new CommunityNumber(3)));
        administrator = bearerFor(UserRole.ADMINISTRATOR, communityA);
        moderatorA = bearerFor(UserRole.MODERATOR, communityA);
        moderatorB = bearerFor(UserRole.MODERATOR, communityB);
        moderatorC = bearerFor(UserRole.MODERATOR, communityC);
        registeredA = bearerFor(UserRole.REGISTERED, communityA);
        registeredB = bearerFor(UserRole.REGISTERED, communityB);
        roomId = createRoom("Main hall");
        hotelId = createVenue("HOTEL", "Sea view");
        restaurantId = createVenue("RESTAURANT", "Old mill");
    }

    String bearerFor(UserRole role, Community community) {
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), role, community.id(),
                new PasswordHash("{argon2}hash"), false, new PrivacyConsent("v1", Instant.now())));
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(user.id(), issued.hash(), Instant.now()));
        return "Bearer " + issued.token();
    }

    String createRoom(String name) throws Exception {
        String body = mockMvc.perform(asJson(post("/api/rooms"), administrator, "{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    String createVenue(String kind, String name) throws Exception {
        String body = mockMvc.perform(asJson(post("/api/venues"), administrator,
                "{\"kind\":\"" + kind + "\",\"name\":\"" + name + "\"}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    MockHttpServletRequestBuilder asJson(MockHttpServletRequestBuilder builder, String bearer, String body) {
        return builder.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    String createWord(String bearer, LocalDate date, String start, String end) throws Exception {
        String body = mockMvc.perform(asJson(post("/api/events"), bearer, wordJson("Palabra", roomId, date, start,
                end, "Psalm 1"))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    String wordJson(String title, String room, LocalDate date, String start, String end, String readings) {
        return "{\"type\":\"WORD\",\"title\":\"" + title + "\",\"roomId\":\"" + room + "\",\"date\":\"" + date
                + "\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\",\"readings\":\"" + readings
                + "\"}";
    }

    String updateJson(long version, String title, String room, LocalDate date, String start, String end,
            String readings) {
        return "{\"version\":" + version + ",\"title\":\"" + title + "\",\"roomId\":\"" + room + "\",\"date\":\""
                + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\",\"readings\":\""
                + readings + "\"}";
    }

    UUID insertEucharist(CommunityId holder, CommunityId... participants) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into event (id, community_id, type, title, event_date, start_time, end_time, created_at, "
                + "version) values (?, ?, 'EUCHARIST', 'Eucharist', ?, '19:00'::time, '21:00'::time, now(), 0)", id,
                holder.value(), saturday());
        for (CommunityId participant : participants) {
            jdbc.update("insert into event_participant (event_id, community_id) values (?, ?)", id,
                    participant.value());
        }
        return id;
    }

    int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    static LocalDate monday() {
        return LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8).with(TemporalAdjusters.nextOrSame(
                DayOfWeek.MONDAY));
    }

    static LocalDate saturday() {
        return monday().plusDays(5);
    }
}
