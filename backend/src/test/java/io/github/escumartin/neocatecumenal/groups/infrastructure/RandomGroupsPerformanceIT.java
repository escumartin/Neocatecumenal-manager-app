package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.groups.domain.CompanionHistory;
import io.github.escumartin.neocatecumenal.groups.domain.CompanionSearch;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.SearchBudget;
import io.github.escumartin.neocatecumenal.groups.domain.SearchCalibration;
import io.github.escumartin.neocatecumenal.groups.domain.SearchOutcome;
import io.github.escumartin.neocatecumenal.groups.domain.SplitMode;
import io.github.escumartin.neocatecumenal.groups.domain.UnitDeal;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraws;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RandomGroupsPerformanceIT {

    private static final int MEMBERS = 80;
    private static final int GROUPS = 20;
    private static final int WARMUP_REQUESTS = 200;
    private static final int MEASURED_REQUESTS = 400;
    private static final long P95_BUDGET_MILLIS = 200;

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

    private String registered;

    @BeforeEach
    void setUp() {
        GroupsApiFixture fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        UUID home = fixture.community(1);
        for (int index = 0; index < MEMBERS; index++) {
            fixture.member(home, "Hermano" + index, "Apellido" + index);
        }
        registered = fixture.bearer(UserRole.REGISTERED, home);
    }

    private long timedDrawMillis() throws Exception {
        long start = System.nanoTime();
        mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, registered)
                .contentType(MediaType.APPLICATION_JSON).content("{\"groupCount\":" + GROUPS + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.groups.length()").value(GROUPS));
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static final long SIXTY_DRAWS_BUDGET_MILLIS = 1500;
    private static final long CALIBRATED_ITERATIONS_BUDGET_MILLIS = 1000;
    private static final int USED_DRAWS = 60;

    private void seedUsedDraws(UUID community, List<UUID> memberIds) {
        Random random = new Random(20261130L);
        for (int order = 0; order < USED_DRAWS; order++) {
            UUID drawId = UUID.randomUUID();
            jdbc.update("insert into groups_used_draw (id, community_id, group_count, marked_at) "
                    + "values (?, ?, ?, now() - make_interval(secs => ?))", drawId, community, GROUPS,
                    (double) (USED_DRAWS - order));
            List<UUID> shuffled = new ArrayList<>(memberIds);
            Collections.shuffle(shuffled, random);
            for (int position = 0; position < shuffled.size(); position++) {
                jdbc.update("insert into groups_used_draw_member (used_draw_id, member_id, group_number) "
                        + "values (?, ?, ?)", drawId, shuffled.get(position), 1 + position % GROUPS);
            }
        }
    }

    @Test
    void aDrawWithSixtyUsedDrawsAnswersUnderOneAndAHalfSeconds() throws Exception {
        UUID home = jdbc.queryForObject("select id from community limit 1", UUID.class);
        List<UUID> memberIds = jdbc.queryForList("select id from community_member where community_id = ?",
                UUID.class, home);
        seedUsedDraws(home, memberIds);
        String moderator = new GroupsApiFixture(jdbc, users, sessions, tokens).bearer(UserRole.MODERATOR, home);

        for (int request = 0; request < 5; request++) {
            long start = System.nanoTime();
            mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, moderator)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"groupCount\":" + GROUPS + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.groups.length()").value(GROUPS))
                    .andExpect(jsonPath("$.drawToken").isNotEmpty());
            long millis = (System.nanoTime() - start) / 1_000_000;

            assertThat(millis).isLessThan(SIXTY_DRAWS_BUDGET_MILLIS);
        }
    }

    @Test
    void theCalibratedIterationsWithEightyMembersTwentyGroupsAndSixtyDrawsFitInOneSecond() {
        List<GroupMember> roster = new ArrayList<>();
        for (int index = 0; index < MEMBERS; index++) {
            roster.add(GroupMembers.member("Given" + index));
        }
        RandomGenerator random = RandomGeneratorFactory.of("L64X128MixRandom").create(11L);
        List<UsedDraw> draws = new ArrayList<>();
        for (int order = 1; order <= USED_DRAWS; order++) {
            Draw draw = UnitDeal.deal(roster, new GroupCount(GROUPS), SplitMode.KEEP_COUPLES, random);
            Map<MemberRef, Integer> groupOf = new HashMap<>();
            draw.groups().forEach(group -> group.members().forEach(member -> groupOf.put(member.id(),
                    group.number())));
            draws.add(UsedDraws.of(UUID.randomUUID(), UsedDraws.COMMUNITY, UsedDraws.START.plusSeconds(order),
                    groupOf, GROUPS));
        }
        CompanionHistory history = CompanionHistory.replay(draws, roster);
        long start = System.nanoTime();

        SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(GROUPS), SplitMode.KEEP_COUPLES,
                history, SearchBudget.iterations(SearchCalibration.ITERATIONS), random);

        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(CALIBRATED_ITERATIONS_BUDGET_MILLIS);
        assertThat(outcome.bestCost()).isLessThanOrEqualTo(outcome.baselineCost());
    }

    @Test
    void aDrawOfEightyMembersInTwentyGroupsAnswersUnder200MillisAtP95() throws Exception {
        for (int request = 0; request < WARMUP_REQUESTS; request++) {
            timedDrawMillis();
        }
        List<Long> samples = new ArrayList<>();
        for (int request = 0; request < MEASURED_REQUESTS; request++) {
            samples.add(timedDrawMillis());
        }
        Collections.sort(samples);

        assertThat(samples.get((int) Math.ceil(MEASURED_REQUESTS * 0.95) - 1)).isLessThan(P95_BUDGET_MILLIS);
    }
}
