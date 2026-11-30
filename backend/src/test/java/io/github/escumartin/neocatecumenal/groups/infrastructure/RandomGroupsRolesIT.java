package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.List;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RandomGroupsRolesIT {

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

    @BeforeEach
    void setUp() {
        fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        home = fixture.community(1);
        away = fixture.community(2);
        fixture.member(home, "Ana", "Pérez");
        fixture.member(home, "Beatriz", null);
        fixture.member(away, "Luis", "Zapata");
        fixture.member(away, "Mateo", "Vega");
        fixture.member(away, "Nora", null);
    }

    private ResultActions draw(String bearer, String body) throws Exception {
        return mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static int totalMembers(String body) {
        return JsonPath.<List<Object>>read(body, "$.groups[*].members[*]").size();
    }

    @Test
    void aModeratorWithoutACommunityGetsTheirOwn() throws Exception {
        String body = draw(fixture.bearer(UserRole.MODERATOR, home), "{\"groupCount\":2}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(totalMembers(body)).isEqualTo(2);
        assertThat(body).contains("Ana", "Beatriz").doesNotContain("Luis", "Mateo", "Nora");
    }

    @Test
    void aModeratorNamingTheirOwnCommunityGetsTheSameMembers() throws Exception {
        String body = draw(fixture.bearer(UserRole.MODERATOR, home),
                "{\"groupCount\":2,\"communityId\":\"" + home + "\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(totalMembers(body)).isEqualTo(2);
        assertThat(body).doesNotContain("Luis", "Mateo", "Nora");
    }

    @Test
    void aModeratorAskingForAnotherCommunityIsForbidden() throws Exception {
        draw(fixture.bearer(UserRole.MODERATOR, home), "{\"groupCount\":2,\"communityId\":\"" + away + "\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @Test
    void anAdministratorGetsTheMembersOfTheCommunityTheyAskFor() throws Exception {
        String body = draw(fixture.bearer(UserRole.ADMINISTRATOR, home),
                "{\"groupCount\":3,\"communityId\":\"" + away + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups", hasSize(3)))
                .andReturn().getResponse().getContentAsString();

        assertThat(totalMembers(body)).isEqualTo(3);
        assertThat(body).contains("Luis", "Mateo", "Nora").doesNotContain("Ana", "Beatriz");
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class)
    void anEmptyCommunityIdIsAnInvalidFormatForEveryRole(UserRole role) throws Exception {
        draw(fixture.bearer(role, home), "{\"groupCount\":2,\"communityId\":\"\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class)
    void aCommunityIdThatIsNotAUuidIsAnInvalidFormatForEveryRole(UserRole role) throws Exception {
        draw(fixture.bearer(role, home), "{\"groupCount\":2,\"communityId\":\"not-a-uuid\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @Test
    void anAdministratorWithoutACommunityMustChooseOne() throws Exception {
        draw(fixture.bearer(UserRole.ADMINISTRATOR, home), "{\"groupCount\":2}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }
}
