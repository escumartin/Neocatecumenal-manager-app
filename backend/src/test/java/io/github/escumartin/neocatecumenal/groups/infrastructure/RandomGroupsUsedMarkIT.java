package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RandomGroupsUsedMarkIT {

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
    private List<UUID> memberIds;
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
        memberIds = new ArrayList<>();
        for (int index = 0; index < 6; index++) {
            memberIds.add(fixture.member(home, "Given" + index, "Family" + index));
        }
        registered = fixture.bearer(UserRole.REGISTERED, home);
        moderator = fixture.bearer(UserRole.MODERATOR, home);
        administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
        awayModerator = fixture.bearer(UserRole.MODERATOR, away);
    }

    private ResultActions draw(String bearer, int groups) throws Exception {
        return mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"groupCount\":" + groups + ",\"communityId\":\"" + home + "\"}"));
    }

    private String drawToken(String bearer, int groups) throws Exception {
        String body = draw(bearer, groups).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.drawToken");
    }

    private ResultActions mark(String bearer, String token) throws Exception {
        return mockMvc.perform(post("/api/random-groups/used").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"drawToken\":\"" + token + "\"}"));
    }

    private static List<List<String>> namesByGroup(String body) {
        List<Map<String, Object>> groups = JsonPath.read(body, "$.groups");
        return groups.stream().map(group -> JsonPath.<List<String>>read(group, "$.members[*].givenName")).toList();
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void theFirstMarkingAnswers201WithLocationAndNoStore() throws Exception {
        MvcResult result = mark(moderator, drawToken(moderator, 2)).andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.groups", hasSize(2)))
                .andExpect(jsonPath("$.groups[*].members[*].givenName", hasSize(6)))
                .andExpect(jsonPath("$.groups[*].members[*].id").isEmpty())
                .andExpect(jsonPath("$.markedAt").isNotEmpty())
                .andReturn();

        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith("/api/random-groups/used/" + id);
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw where id = ?::uuid", Integer.class,
                id)).isEqualTo(1);
    }

    @Test
    void markingTheSameTokenAgainAnswers200WithTheSameDrawAndStoresNothingNew() throws Exception {
        String token = drawToken(moderator, 3);
        String first = mark(moderator, token).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();

        String second = mark(moderator, token).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        assertThat(JsonPath.<String>read(second, "$.id")).isEqualTo(JsonPath.<String>read(first, "$.id"));
        assertThat(JsonPath.<String>read(second, "$.markedAt")).isEqualTo(JsonPath.<String>read(first, "$.markedAt"));
        assertThat(count("groups_used_draw")).isEqualTo(1);
        assertThat(count("groups_used_draw_member")).isEqualTo(6);
    }

    @Test
    void anAdministratorCanMarkTheDrawOfTheCommunity() throws Exception {
        String token = drawToken(administrator, 2);
        mark(administrator, token).andExpect(status().isCreated());
        assertThat(count("groups_used_draw")).isEqualTo(1);
    }

    @Test
    void aMarkedDrawKeepsItsPairsApartInTheNextDraw() throws Exception {
        String firstBody = draw(moderator, 3).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        mark(moderator, JsonPath.read(firstBody, "$.drawToken")).andExpect(status().isCreated());

        String secondBody = draw(moderator, 3).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        List<List<String>> firstGroups = namesByGroup(firstBody);
        List<List<String>> secondGroups = namesByGroup(secondBody);
        assertThat(firstGroups).hasSize(3);
        for (List<String> pair : firstGroups) {
            assertThat(secondGroups).noneMatch(group -> group.containsAll(pair));
        }
    }

    @Test
    void anUnmarkedDrawLeavesNoTableRowAndTheNextDrawIsUnaffected() throws Exception {
        draw(moderator, 3).andExpect(status().isOk());
        draw(administrator, 3).andExpect(status().isOk());

        assertThat(count("groups_used_draw")).isZero();
        assertThat(count("groups_used_draw_member")).isZero();
    }

    @Test
    void anUnknownOrAlteredTokenIsAConflictDrawExpired() throws Exception {
        mark(moderator, "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DRAW_EXPIRED"));
        String token = drawToken(moderator, 2);
        mark(moderator, token.substring(0, token.length() - 3) + "AAA").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DRAW_EXPIRED"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @Test
    void aDeactivatedCommunityIsAConflict() throws Exception {
        String token = drawToken(moderator, 2);
        jdbc.update("update community set status = 'DEACTIVATED' where id = ?", home);
        jdbc.update("update identity_community set active = false where id = ?", home);

        mark(moderator, token).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNITY_DEACTIVATED"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @Test
    void aRegisteredUserIsForbiddenEvenWithAValidToken() throws Exception {
        String token = drawToken(moderator, 2);

        mark(registered, token).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @Test
    void aModeratorOfAnotherCommunityCannotUseTheToken() throws Exception {
        String token = drawToken(moderator, 2);

        mark(awayModerator, token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DRAW_EXPIRED"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @Test
    void aRequestWithoutSessionIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/random-groups/used").contentType(MediaType.APPLICATION_JSON)
                .content("{\"drawToken\":\"abc\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void aMissingTokenIsRequired() throws Exception {
        mockMvc.perform(post("/api/random-groups/used").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("drawToken"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
    }

    @ParameterizedTest
    @ValueSource(ints = {8193, 20000})
    void aTokenLongerThanEightKilobytesIsInvalid(int length) throws Exception {
        mark(moderator, "A".repeat(length)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("drawToken"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"));
    }

    @Test
    void theTokenIsPresentForModeratorsAndAdministratorsAndAbsentForRegisteredUsers() throws Exception {
        draw(moderator, 2).andExpect(status().isOk()).andExpect(jsonPath("$.drawToken").isNotEmpty());
        draw(administrator, 2).andExpect(status().isOk()).andExpect(jsonPath("$.drawToken").isNotEmpty());
        draw(registered, 2).andExpect(status().isOk()).andExpect(jsonPath("$.drawToken").doesNotExist());
    }

    @Test
    void aMemberDeletedBetweenDrawingAndMarkingIsLeftOut() throws Exception {
        String token = drawToken(moderator, 2);
        jdbc.update("delete from community_member where id = ?", memberIds.get(0));

        mark(moderator, token).andExpect(status().isCreated())
                .andExpect(jsonPath("$.groups[*].members[*].givenName", hasSize(5)));
        assertThat(count("groups_used_draw_member")).isEqualTo(5);
    }

    @Test
    void aDrawDeletedThroughTheApiCannotBeMarkedAgainWithTheSameToken() throws Exception {
        String token = drawToken(moderator, 2);
        String created = mark(moderator, token).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        String id = JsonPath.read(created, "$.id");
        mockMvc.perform(delete("/api/random-groups/used/" + id).header(HttpHeaders.AUTHORIZATION, moderator))
                .andExpect(status().isNoContent());

        mark(moderator, token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DRAW_EXPIRED"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @Test
    void aTokenCannotBeMarkedByAnotherUserOfTheSameCommunity() throws Exception {
        String token = drawToken(moderator, 2);
        String colleague = fixture.bearer(UserRole.MODERATOR, home);

        mark(colleague, token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DRAW_EXPIRED"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void anEmptyOrBlankTokenIsAValidationErrorOnTheDrawTokenField(String token) throws Exception {
        mark(moderator, token).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("drawToken"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
        assertThat(count("groups_used_draw")).isZero();
    }

    @Test
    void twoConcurrentMarkingsOfDifferentDrawsAreBothStored() throws Exception {
        String first = drawToken(moderator, 2);
        String second = drawToken(moderator, 2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(
                    () -> mark(moderator, first).andReturn().getResponse().getStatus(),
                    () -> mark(moderator, second).andReturn().getResponse().getStatus());
            for (Future<Integer> result : executor.invokeAll(tasks)) {
                assertThat(result.get()).isEqualTo(201);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(count("groups_used_draw")).isEqualTo(2);
    }
}
