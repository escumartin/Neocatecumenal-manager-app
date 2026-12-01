package io.github.escumartin.neocatecumenal.community.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.UUID;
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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MarriageControllerTest {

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

    private CommunityApiFixture fixture;
    private UUID home;
    private UUID away;
    private String administrator;
    private String moderator;
    private String registered;
    private UUID ana;
    private UUID luis;

    @BeforeEach
    void setUp() {
        fixture = new CommunityApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        home = fixture.community(1);
        away = fixture.community(2);
        administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
        moderator = fixture.bearer(UserRole.MODERATOR, home);
        registered = fixture.bearer(UserRole.REGISTERED, home);
        ana = fixture.member(home, "Ana", "Pérez");
        luis = fixture.member(home, "Luis", "Gómez");
    }

    private ResultActions register(String bearer, UUID member, String body) throws Exception {
        return mockMvc.perform(put("/api/members/" + member + "/spouse").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions register(String bearer, UUID member, UUID spouse) throws Exception {
        return register(bearer, member, "{\"spouseId\":\"" + spouse + "\"}");
    }

    private ResultActions dissolve(String bearer, UUID member) throws Exception {
        return mockMvc.perform(delete("/api/members/" + member + "/spouse").header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private ResultActions read(String bearer, UUID member) throws Exception {
        return mockMvc.perform(get("/api/members/" + member).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private UUID spouseOf(UUID member) {
        return jdbc.queryForObject("select spouse_id from community_member where id = ?", UUID.class, member);
    }

    @Test
    void aModeratorRegistersAMarriageAndTheResponseCarriesTheSpouse() throws Exception {
        register(moderator, ana, luis)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ana.toString()))
                .andExpect(jsonPath("$.spouse.id").value(luis.toString()))
                .andExpect(jsonPath("$.spouse.givenName").value("Luis"))
                .andExpect(jsonPath("$.spouse.surnames").value("Gómez"))
                .andExpect(jsonPath("$.spouse.mobile").doesNotExist());

        assertThat(spouseOf(ana)).isEqualTo(luis);
        assertThat(spouseOf(luis)).isEqualTo(ana);
    }

    @Test
    void anAdministratorRegistersAMarriageInAnyCommunity() throws Exception {
        register(administrator, ana, luis).andExpect(status().isOk());

        assertThat(spouseOf(ana)).isEqualTo(luis);
    }

    @Test
    void bothMembersShowTheSpouseToTheModeratorAndTheAdministrator() throws Exception {
        register(moderator, ana, luis).andExpect(status().isOk());

        read(moderator, luis).andExpect(status().isOk()).andExpect(jsonPath("$.spouse.id").value(ana.toString()));
        read(administrator, ana).andExpect(status().isOk()).andExpect(jsonPath("$.spouse.id").value(luis.toString()));
    }

    @Test
    void aRegisteredUserNeverSeesTheSpouseNorTheDirectoryEntries() throws Exception {
        fixture.marry(ana, luis);

        read(registered, ana).andExpect(status().isOk()).andExpect(jsonPath("$.spouse").doesNotExist());
        mockMvc.perform(get("/api/members").header(HttpHeaders.AUTHORIZATION, registered))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].spouse").doesNotExist())
                .andExpect(jsonPath("$[1].spouse").doesNotExist());
    }

    @Test
    void theDirectoryNeverShowsTheSpouseNotEvenToAModerator() throws Exception {
        fixture.marry(ana, luis);

        mockMvc.perform(get("/api/members").header(HttpHeaders.AUTHORIZATION, moderator))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].spouse").doesNotExist());
    }

    @Test
    void aDeactivatedCommunityShowsTheSpouseOnlyToTheAdministrator() throws Exception {
        fixture.marry(ana, luis);
        fixture.deactivate(home);

        read(administrator, ana).andExpect(status().isOk()).andExpect(jsonPath("$.spouse.id").value(luis.toString()));
        read(moderator, ana).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
    }

    @Test
    void aRegisteredUserIsForbiddenEvenOnTheirOwnMember() throws Exception {
        jdbc.update("update community_member set user_id = (select user_id from identity_session "
                + "order by created_at desc limit 1) where id = ?", ana);

        register(registered, ana, luis).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        dissolve(registered, ana).andExpect(status().isForbidden());

        assertThat(spouseOf(ana)).isNull();
    }

    @Test
    void aModeratorOfAnotherCommunityGetsNotFoundWithoutLearningIfTheMemberExists() throws Exception {
        UUID foreign = fixture.member(away, "Eva", "Ruiz");
        UUID foreignSpouse = fixture.member(away, "Pepe", "Ruiz");

        register(moderator, foreign, foreignSpouse).andExpect(status().isNotFound());
        register(moderator, UUID.randomUUID(), foreignSpouse).andExpect(status().isNotFound());
        dissolve(moderator, foreign).andExpect(status().isNotFound());

        assertThat(spouseOf(foreign)).isNull();
    }

    @Test
    void registeringAMemberAlreadyMarriedIsAConflict() throws Exception {
        UUID eva = fixture.member(home, "Eva", "Ruiz");
        fixture.marry(ana, luis);

        register(moderator, ana, eva).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_ALREADY_MARRIED"));
        register(moderator, eva, luis).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_ALREADY_MARRIED"));

        assertThat(spouseOf(eva)).isNull();
    }

    @Test
    void dissolvingASingleMemberIsAConflict() throws Exception {
        dissolve(moderator, ana).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_MARRIED"));
    }

    @Test
    void dissolvingLeavesBothMembersSingle() throws Exception {
        fixture.marry(ana, luis);

        dissolve(moderator, luis).andExpect(status().isNoContent());

        assertThat(spouseOf(ana)).isNull();
        assertThat(spouseOf(luis)).isNull();
    }

    @Test
    void aDeactivatedCommunityRejectsRegisteringAndDissolvingEvenToTheAdministrator() throws Exception {
        UUID eva = fixture.member(home, "Eva", "Ruiz");
        UUID pepe = fixture.member(home, "Pepe", "Ruiz");
        fixture.marry(ana, luis);
        fixture.deactivate(home);

        for (String bearer : new String[] {administrator, moderator}) {
            register(bearer, eva, pepe).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
            dissolve(bearer, ana).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
        }
        assertThat(spouseOf(ana)).isEqualTo(luis);
        assertThat(spouseOf(eva)).isNull();
    }

    @Test
    void marryingTheSameMemberFailsOnTheSpouseField() throws Exception {
        register(moderator, ana, ana).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("spouseId"))
                .andExpect(jsonPath("$.errors[0].code").value("SPOUSE_IS_SAME_MEMBER"));
    }

    @Test
    void anUnknownSpouseAndASpouseOfAnotherCommunityFailTheSameWay() throws Exception {
        UUID foreign = fixture.member(away, "Eva", "Ruiz");

        for (UUID spouse : new UUID[] {UUID.randomUUID(), foreign}) {
            register(moderator, ana, spouse).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.errors[0].field").value("spouseId"))
                    .andExpect(jsonPath("$.errors[0].code").value("MEMBER_NOT_IN_COMMUNITY"));
        }
        assertThat(spouseOf(foreign)).isNull();
    }

    @Test
    void aMissingSpouseIdIsRequired() throws Exception {
        register(moderator, ana, "{}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("spouseId"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
    }

    @Test
    void bothEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(put("/api/members/" + ana + "/spouse").contentType(MediaType.APPLICATION_JSON)
                .content("{\"spouseId\":\"" + luis + "\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/members/" + ana + "/spouse")).andExpect(status().isUnauthorized());
    }
}
