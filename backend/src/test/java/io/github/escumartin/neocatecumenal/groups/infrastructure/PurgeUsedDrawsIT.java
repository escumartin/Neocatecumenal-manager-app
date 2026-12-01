package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class PurgeUsedDrawsIT {

    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private PurgeUsedDraws purge;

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
    private UUID deleted;
    private UUID moved;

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
        deleted = UUID.randomUUID();
        moved = fixture.member(away, "Elena", "Epsilon");
    }

    private int rowsOf(UUID member) {
        return jdbc.queryForObject("select count(*) from groups_used_draw_member where member_id = ?",
                Integer.class, member);
    }

    private int draws() {
        return jdbc.queryForObject("select count(*) from groups_used_draw", Integer.class);
    }

    @Test
    void membersDeletedOrMovedWithoutEventLeaveNoTraceAndTheRestIsIntact() {
        UUID mixed = fixture.usedDraw(home, START, 2, Map.of(ana, 1, luis, 1, marta, 2, deleted, 2, moved, 2));
        UUID intact = fixture.usedDraw(home, START.plusSeconds(60), 2, Map.of(ana, 1, luis, 1, marta, 2, pablo, 2));

        purge.purgeAll();

        assertThat(rowsOf(deleted)).isZero();
        assertThat(rowsOf(moved)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member where used_draw_id = ?",
                Integer.class, mixed)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member where used_draw_id = ?",
                Integer.class, intact)).isEqualTo(4);
    }

    @Test
    void drawsLeftWithFewerThanTwoMembersAreDeleted() {
        fixture.usedDraw(home, START, 2, Map.of(ana, 1, deleted, 2));
        UUID intact = fixture.usedDraw(home, START.plusSeconds(60), 2, Map.of(ana, 1, luis, 1, marta, 2));

        purge.purgeAll();

        assertThat(draws()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw where id = ?", Integer.class, intact))
                .isEqualTo(1);
    }

    @Test
    void aCommunityWithoutMembersLosesItsHistory() {
        jdbc.update("delete from community_member where community_id = ?", home);
        fixture.usedDraw(home, START, 2, Map.of(ana, 1, luis, 2));

        purge.purgeAll();

        assertThat(draws()).isZero();
    }

    @Test
    void aSecondRunChangesNothing() {
        fixture.usedDraw(home, START, 2, Map.of(ana, 1, luis, 1, marta, 2, deleted, 2));
        purge.purgeAll();

        purge.purgeAll();

        assertThat(draws()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member", Integer.class))
                .isEqualTo(3);
    }
}
