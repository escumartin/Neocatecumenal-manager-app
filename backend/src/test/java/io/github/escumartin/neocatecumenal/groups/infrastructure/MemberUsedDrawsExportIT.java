package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.time.Instant;
import java.util.Map;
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
class MemberUsedDrawsExportIT {

    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Autowired
    private SessionRepository sessions;

    @Autowired
    private SessionTokenIssuer tokens;

    private GroupsApiFixture fixture;
    private UUID home;
    private UUID away;
    private UUID ana;
    private UUID luis;
    private UUID marta;
    private UUID pablo;
    private String registered;
    private String moderator;
    private String administrator;
    private String awayModerator;

    @BeforeEach
    void setUp() {
        fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        home = fixture.community(1);
        away = fixture.community(2);
        ana = fixture.member(home, "Ana", "Alpha");
        luis = fixture.member(home, "Luis", "Beta");
        marta = fixture.member(home, "Marta", "Gamma");
        pablo = fixture.member(home, "Pablo", "Delta");
        registered = fixture.bearer(UserRole.REGISTERED, home);
        moderator = fixture.bearer(UserRole.MODERATOR, home);
        administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
        awayModerator = fixture.bearer(UserRole.MODERATOR, away);
        fixture.usedDraw(home, START, 2, Map.of(ana, 1, luis, 1, marta, 2, pablo, 2));
        fixture.usedDraw(home, START.plusSeconds(60), 2, Map.of(ana, 2, marta, 2, luis, 1, pablo, 1));
    }

    private ResultActions export(String bearer, UUID member) throws Exception {
        return mockMvc.perform(get("/api/members/" + member + "/used-random-groups").header(
                HttpHeaders.AUTHORIZATION, bearer));
    }

    @Test
    void aModeratorExportsTheDrawsOfAMemberNewestFirstWithGroupNumberAndCompanionNames() throws Exception {
        export(moderator, ana).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].markedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].groupNumber").value(2))
                .andExpect(jsonPath("$[0].companions[*].givenName").value(org.hamcrest.Matchers.contains("Marta")))
                .andExpect(jsonPath("$[1].groupNumber").value(1))
                .andExpect(jsonPath("$[1].companions[*].givenName").value(org.hamcrest.Matchers.contains("Luis")));
    }

    @Test
    void companionsCarryNoIds() throws Exception {
        String body = export(moderator, ana).andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(luis.toString(), marta.toString(), pablo.toString(), ana.toString());
        export(moderator, ana).andExpect(jsonPath("$[*].companions[*].id").isEmpty());
    }

    @Test
    void aMemberWithoutDrawsGetsAnEmptyList() throws Exception {
        UUID other = fixture.member(home, "Elena", "Epsilon");

        export(moderator, other).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void anAdministratorExportsAnyCommunity() throws Exception {
        export(administrator, ana).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void aRegisteredUserGets403() throws Exception {
        export(registered, ana).andExpect(status().isForbidden());
    }

    @Test
    void aModeratorOfAnotherCommunityGetsTheSame404AsForAnUnknownMember() throws Exception {
        String foreign = export(awayModerator, ana).andExpect(status().isNotFound()).andReturn().getResponse()
                .getContentAsString();
        String unknown = export(awayModerator, UUID.randomUUID()).andExpect(status().isNotFound()).andReturn()
                .getResponse().getContentAsString();

        assertThat(foreign).isEqualTo(unknown);
    }

    @Test
    void withoutASessionTheAnswerIs401() throws Exception {
        mockMvc.perform(get("/api/members/" + ana + "/used-random-groups")).andExpect(status().isUnauthorized());
    }

    @Test
    void aDeactivatedCommunityRejectsTheModeratorButNotTheAdministrator() throws Exception {
        jdbc.update("update community set status = 'DEACTIVATED' where id = ?", home);
        jdbc.update("update identity_community set active = false where id = ?", home);

        export(moderator, ana).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
        export(administrator, ana).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
    }
}
