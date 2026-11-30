package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RandomGroupsAccessIT {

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

    @MockitoSpyBean
    private CommunityRosters rosters;

    private GroupsApiFixture fixture;
    private UUID home;
    private UUID away;
    private UUID closed;

    @BeforeEach
    void setUp() {
        fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        home = fixture.community(1);
        away = fixture.community(2);
        closed = fixture.deactivatedCommunity(3);
        fixture.member(home, "Ana", "Pérez");
        fixture.member(away, "Luis", "Zapata");
        fixture.member(closed, "Eva", "Ruiz");
    }

    private ResultActions draw(String bearer, String body) throws Exception {
        var request = post("/api/random-groups").contentType(MediaType.APPLICATION_JSON).content(body);
        return mockMvc.perform(bearer == null ? request : request.header(HttpHeaders.AUTHORIZATION, bearer));
    }

    @Test
    void withoutASessionTheAnswerIsUnauthorized() throws Exception {
        draw(null, "{\"groupCount\":2}").andExpect(status().isUnauthorized());
    }

    @Test
    void aDeletedUserIsUnauthorized() throws Exception {
        draw(fixture.bearerOfDeletedUser(UserRole.REGISTERED, home), "{\"groupCount\":2}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aPendingPrivacyNoticeIsForbidden() throws Exception {
        draw(fixture.bearerWithNoticePending(UserRole.REGISTERED, home), "{\"groupCount\":2}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRIVACY_NOTICE_PENDING"));
    }

    @Test
    void aPendingInitialPasswordChangeIsForbidden() throws Exception {
        draw(fixture.bearerWithPasswordChangePending(UserRole.REGISTERED, home), "{\"groupCount\":2}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"REGISTERED", "MODERATOR"})
    void anotherCommunityIsTheSameForbiddenWhetherItExistsOrNot(UserRole role) throws Exception {
        String bearer = fixture.bearer(role, home);

        String existing = draw(bearer, "{\"groupCount\":2,\"communityId\":\"" + away + "\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN")).andReturn()
                .getResponse().getContentAsString();
        String unknown = draw(bearer, "{\"groupCount\":2,\"communityId\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isForbidden()).andReturn().getResponse().getContentAsString();

        assertThat(existing).isEqualTo(unknown);
        assertThat(existing).doesNotContain("Zapata", "Luis");
        verify(rosters, never()).rosterOf(any());
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void aDeactivatedCommunityIsAConflictForEveryRole(UserRole role) throws Exception {
        String bearer = fixture.bearer(role, closed);
        String body = role == UserRole.ADMINISTRATOR
                ? "{\"groupCount\":2,\"communityId\":\"" + closed + "\"}" : "{\"groupCount\":2}";

        draw(bearer, body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @Test
    void anAdministratorAsksForAnUnknownCommunityAndGetsNotFound() throws Exception {
        draw(fixture.bearer(UserRole.ADMINISTRATOR, home),
                "{\"groupCount\":2,\"communityId\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void aRegisteredUserNeverReceivesMembersOfAnotherCommunity() throws Exception {
        String body = draw(fixture.bearer(UserRole.REGISTERED, home), "{\"groupCount\":2}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Ana").doesNotContain("Luis", "Eva");
    }
}
