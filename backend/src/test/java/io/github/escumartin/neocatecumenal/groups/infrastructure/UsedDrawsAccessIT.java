package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
class UsedDrawsAccessIT {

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
    private List<UUID> homeMembers;
    private List<UUID> awayMembers;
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
        homeMembers = members(home, 4, "Home");
        awayMembers = members(away, 4, "Away");
        registered = fixture.bearer(UserRole.REGISTERED, home);
        moderator = fixture.bearer(UserRole.MODERATOR, home);
        administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
        awayModerator = fixture.bearer(UserRole.MODERATOR, away);
    }

    private List<UUID> members(UUID community, int size, String prefix) {
        List<UUID> ids = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            ids.add(fixture.member(community, prefix + index, "Family" + index));
        }
        return ids;
    }

    private UUID drawOf(UUID community, List<UUID> members, int order) {
        Map<UUID, Integer> groupOf = new HashMap<>();
        for (int index = 0; index < members.size(); index++) {
            groupOf.put(members.get(index), 1 + index % 2);
        }
        return fixture.usedDraw(community, START.plusSeconds(order), 2, groupOf);
    }

    private ResultActions list(String bearer, String query) throws Exception {
        return mockMvc.perform(get("/api/random-groups/used" + query).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private ResultActions remove(String bearer, UUID drawId) throws Exception {
        return mockMvc.perform(delete("/api/random-groups/used/" + drawId).header(HttpHeaders.AUTHORIZATION,
                bearer));
    }

    private int drawsOf(UUID community) {
        return jdbc.queryForObject("select count(*) from groups_used_draw where community_id = ?", Integer.class,
                community);
    }

    @Test
    void aModeratorListsTheOwnCommunityNewestFirstWithNamesAndNoStore() throws Exception {
        UUID older = drawOf(home, homeMembers, 1);
        UUID newer = drawOf(home, homeMembers, 2);

        list(moderator, "").andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(newer.toString()))
                .andExpect(jsonPath("$[1].id").value(older.toString()))
                .andExpect(jsonPath("$[0].markedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].groups", hasSize(2)))
                .andExpect(jsonPath("$[0].groups[*].members[*].givenName", hasSize(4)))
                .andExpect(jsonPath("$[0].groups[*].members[*].id").isEmpty());
    }

    @Test
    void aModeratorMaySendTheirOwnCommunityId() throws Exception {
        drawOf(home, homeMembers, 1);

        list(moderator, "?communityId=" + home).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void anAdministratorListsTheCommunityItAsksFor() throws Exception {
        drawOf(away, awayMembers, 1);

        list(administrator, "?communityId=" + away).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void anAdministratorWithoutCommunityIdGets422() throws Exception {
        list(administrator, "").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"));
    }

    @Test
    void anAdministratorAskingForAnUnknownCommunityGets404() throws Exception {
        list(administrator, "?communityId=" + UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @Test
    void aRegisteredUserGets403OnListAndDelete() throws Exception {
        UUID draw = drawOf(home, homeMembers, 1);

        list(registered, "").andExpect(status().isForbidden());
        remove(registered, draw).andExpect(status().isForbidden());
        assertThat(drawsOf(home)).isEqualTo(1);
    }

    @Test
    void aModeratorAskingForAnotherCommunityGets403() throws Exception {
        drawOf(away, awayMembers, 1);

        list(moderator, "?communityId=" + away).andExpect(status().isForbidden());
    }

    @Test
    void aModeratorDeletingTheDrawOfAnotherCommunityGetsTheSame404AsForAnUnknownId() throws Exception {
        UUID foreign = drawOf(away, awayMembers, 1);

        String foreignBody = remove(moderator, foreign).andExpect(status().isNotFound()).andReturn().getResponse()
                .getContentAsString();
        String unknownBody = remove(moderator, UUID.randomUUID()).andExpect(status().isNotFound()).andReturn()
                .getResponse().getContentAsString();

        assertThat(foreignBody).isEqualTo(unknownBody);
        assertThat(drawsOf(away)).isEqualTo(1);
    }

    @Test
    void aModeratorDeletesAndAnAdministratorDeletesWithTheirCommunity() throws Exception {
        UUID own = drawOf(home, homeMembers, 1);
        UUID foreign = drawOf(away, awayMembers, 2);

        remove(moderator, own).andExpect(status().isNoContent());
        remove(administrator, foreign).andExpect(status().isNoContent());

        assertThat(drawsOf(home)).isZero();
        assertThat(drawsOf(away)).isZero();
    }

    @Test
    void aDeletedDrawNoLongerAppearsInTheList() throws Exception {
        UUID keep = drawOf(home, homeMembers, 1);
        UUID drop = drawOf(home, homeMembers, 2);

        remove(moderator, drop).andExpect(status().isNoContent());

        list(moderator, "").andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id")
                .value(keep.toString()));
    }

    @Test
    void aDeactivatedCommunityStillListsButRejectsDeleting() throws Exception {
        UUID draw = drawOf(home, homeMembers, 1);
        jdbc.update("update community set status = 'DEACTIVATED' where id = ?", home);
        jdbc.update("update identity_community set active = false where id = ?", home);

        list(moderator, "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        remove(moderator, draw).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
        remove(administrator, draw).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
        assertThat(drawsOf(home)).isEqualTo(1);
    }

    @Test
    void withoutASessionBothEndpointsGet401() throws Exception {
        UUID draw = drawOf(home, homeMembers, 1);

        mockMvc.perform(get("/api/random-groups/used")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/random-groups/used/" + draw)).andExpect(status().isUnauthorized());
    }

    @Test
    void atMostSixtyDrawsAreReturned() throws Exception {
        for (int order = 1; order <= 65; order++) {
            drawOf(home, homeMembers, order);
        }

        list(moderator, "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(60)));
    }

    @Test
    void listingSixtyDrawsOfEightyMembersAnswersInUnderThreeHundredMilliseconds() throws Exception {
        List<UUID> many = new ArrayList<>(members(home, 76, "Many"));
        many.addAll(homeMembers);
        for (int order = 1; order <= 60; order++) {
            drawOf(home, many, order);
        }
        list(moderator, "").andExpect(status().isOk());

        long started = System.nanoTime();
        list(moderator, "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(60)));
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

        assertThat(elapsedMillis).isLessThan(300);
    }

    @Test
    void aModeratorOfAnotherCommunityDoesNotSeeTheHistoryOfHome() throws Exception {
        drawOf(home, homeMembers, 1);

        list(awayModerator, "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }
}
