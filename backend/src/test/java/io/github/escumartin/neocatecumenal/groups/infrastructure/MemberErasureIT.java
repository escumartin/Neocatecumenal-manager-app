package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MemberErasureIT {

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
    private UUID first;
    private UUID second;
    private String administrator;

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
        fixture.marry(ana, luis);
        first = fixture.usedDraw(home, START, 2, Map.of(ana, 1, luis, 1, marta, 2, pablo, 2));
        second = fixture.usedDraw(home, START.plusSeconds(60), 2, Map.of(ana, 1, marta, 1, luis, 2, pablo, 2));
        administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
    }

    private int rowsOf(UUID member) {
        return jdbc.queryForObject("select count(*) from groups_used_draw_member where member_id = ?",
                Integer.class, member);
    }

    private int rowsOfDraw(UUID draw) {
        return jdbc.queryForObject("select count(*) from groups_used_draw_member where used_draw_id = ?",
                Integer.class, draw);
    }

    private UUID spouseOf(UUID member) {
        return jdbc.queryForObject("select spouse_id from community_member where id = ?", UUID.class, member);
    }

    @Test
    void deletingAMarriedMemberLeavesTheSpouseSingleAndRemovesTheMemberFromEveryDraw() throws Exception {
        mockMvc.perform(delete("/api/members/" + ana).header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(status().isNoContent());

        assertThat(spouseOf(luis)).isNull();
        assertThat(rowsOf(ana)).isZero();
        assertThat(rowsOfDraw(first)).isEqualTo(3);
        assertThat(rowsOfDraw(second)).isEqualTo(3);
        assertThat(rowsOf(luis)).isEqualTo(2);
        assertThat(rowsOf(marta)).isEqualTo(2);
        assertThat(rowsOf(pablo)).isEqualTo(2);
    }

    @Test
    void deletingTheMemberDeletesTheDrawsLeftWithFewerThanTwoMembers() throws Exception {
        UUID pair = fixture.usedDraw(home, START.plusSeconds(120), 2, Map.of(ana, 1, luis, 2));

        mockMvc.perform(delete("/api/members/" + ana).header(HttpHeaders.AUTHORIZATION, administrator))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw where id = ?", Integer.class, pair))
                .isZero();
    }

    @Test
    void transferringAMarriedMemberLeavesTheSpouseSingleAndRemovesTheMemberFromTheOriginHistory() throws Exception {
        mockMvc.perform(post("/api/members/" + ana + "/transfer").header(HttpHeaders.AUTHORIZATION, administrator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"communityId\":\"" + away + "\"}"))
                .andExpect(status().isOk());

        assertThat(spouseOf(luis)).isNull();
        assertThat(spouseOf(ana)).isNull();
        assertThat(rowsOf(ana)).isZero();
        assertThat(rowsOfDraw(first)).isEqualTo(3);
        assertThat(rowsOfDraw(second)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw where community_id = ?",
                Integer.class, away)).isZero();
    }

    @Test
    void aFailingConsumerRollsBackTheWholeDeletion() throws Exception {
        jdbc.execute("alter table groups_used_draw_member rename to groups_used_draw_member_hidden");
        try {
            mockMvc.perform(delete("/api/members/" + ana).header(HttpHeaders.AUTHORIZATION, administrator))
                    .andExpect(status().is5xxServerError());
        } finally {
            jdbc.execute("alter table groups_used_draw_member_hidden rename to groups_used_draw_member");
        }

        assertThat(jdbc.queryForObject("select count(*) from community_member where id = ?", Integer.class, ana))
                .isEqualTo(1);
        assertThat(spouseOf(luis)).isEqualTo(ana);
        assertThat(rowsOf(ana)).isEqualTo(2);
    }
}
