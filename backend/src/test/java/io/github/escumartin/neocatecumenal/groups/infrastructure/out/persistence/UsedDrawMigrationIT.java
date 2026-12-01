package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import static io.github.escumartin.neocatecumenal.FlywayTestSupport.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class UsedDrawMigrationIT {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String CHECK_VIOLATION = "23514";
    private static final String NOT_NULL_VIOLATION = "23502";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void connect() {
        DataSource dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    }

    @BeforeEach
    void emptyTables() {
        jdbc.execute("truncate groups_used_draw cascade");
    }

    private UUID insertDraw(int groupCount) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into groups_used_draw (id, community_id, group_count, marked_at) "
                + "values (?, ?, ?, now())", id, UUID.randomUUID(), groupCount);
        return id;
    }

    private void insertMember(UUID drawId, UUID memberId, int groupNumber) {
        jdbc.update("insert into groups_used_draw_member (used_draw_id, member_id, group_number) values (?, ?, ?)",
                drawId, memberId, groupNumber);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 20})
    void groupCountsWithinRangeAreAccepted(int groupCount) {
        insertDraw(groupCount);

        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw", Integer.class)).isOne();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 21, 0})
    void groupCountsOutsideTwoToTwentyAreRejected(int groupCount) {
        assertSqlState(() -> insertDraw(groupCount), CHECK_VIOLATION);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 20})
    void groupNumbersWithinRangeAreAccepted(int number) {
        insertMember(insertDraw(3), UUID.randomUUID(), number);

        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member", Integer.class)).isOne();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 21})
    void groupNumbersOutsideOneToTwentyAreRejected(int number) {
        UUID draw = insertDraw(3);

        assertSqlState(() -> insertMember(draw, UUID.randomUUID(), number), CHECK_VIOLATION);
    }

    @Test
    void markedAtIsRequired() {
        assertSqlState(() -> jdbc.update("insert into groups_used_draw (id, community_id, group_count, marked_at) "
                + "values (?, ?, 3, null)", UUID.randomUUID(), UUID.randomUUID()), NOT_NULL_VIOLATION);
    }

    @Test
    void communityIdIsRequired() {
        assertSqlState(() -> jdbc.update("insert into groups_used_draw (id, community_id, group_count, marked_at) "
                + "values (?, null, 3, now())", UUID.randomUUID()), NOT_NULL_VIOLATION);
    }

    @Test
    void aMemberAppearsOnceInADraw() {
        UUID draw = insertDraw(3);
        UUID member = UUID.randomUUID();
        insertMember(draw, member, 1);

        assertSqlState(() -> insertMember(draw, member, 2), UNIQUE_VIOLATION);
    }

    @Test
    void theSameMemberCanAppearInDifferentDraws() {
        UUID member = UUID.randomUUID();

        insertMember(insertDraw(3), member, 1);
        insertMember(insertDraw(3), member, 2);

        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member where member_id = ?",
                Integer.class, member)).isEqualTo(2);
    }

    @Test
    void deletingADrawDeletesItsMembers() {
        UUID draw = insertDraw(3);
        insertMember(draw, UUID.randomUUID(), 1);
        insertMember(draw, UUID.randomUUID(), 2);

        jdbc.update("delete from groups_used_draw where id = ?", draw);

        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member", Integer.class)).isZero();
    }

    @Test
    void membersOfAMissingDrawAreRejected() {
        assertSqlState(() -> insertMember(UUID.randomUUID(), UUID.randomUUID(), 1), "23503");
    }

    @Test
    void theLookupIndexesExist() {
        List<String> indexes = jdbc.queryForList(
                "select indexname from pg_indexes where tablename in ('groups_used_draw', 'groups_used_draw_member')",
                String.class);

        assertThat(indexes).contains("idx_groups_used_draw_community_marked", "idx_groups_used_draw_member_member");
    }

    @Test
    void thereIsNoForeignKeyTowardsTheCommunityModule() {
        Integer references = jdbc.queryForObject("""
                select count(*) from information_schema.table_constraints
                where table_name in ('groups_used_draw', 'groups_used_draw_member')
                and constraint_type = 'FOREIGN KEY' and constraint_name not like '%used_draw_id%'
                """, Integer.class);

        assertThat(references).isZero();
    }
}
