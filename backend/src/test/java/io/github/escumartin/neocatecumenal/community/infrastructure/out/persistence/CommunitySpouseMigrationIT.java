package io.github.escumartin.neocatecumenal.community.infrastructure.out.persistence;

import static io.github.escumartin.neocatecumenal.FlywayTestSupport.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class CommunitySpouseMigrationIT {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String CHECK_VIOLATION = "23514";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static DataSource dataSource;
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void connect() {
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
    }

    @BeforeEach
    void freshSchema() {
        Flyway.configure().dataSource(dataSource).cleanDisabled(false).load().clean();
        migrateTo("8");
    }

    private static void migrateTo(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target(target).load()
                .migrate();
    }

    private UUID insertCommunity(int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into community (id, number, status, version) values (?, ?, 'ACTIVE', 0)", id, number);
        return id;
    }

    private UUID insertMember(UUID communityId, String givenName) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into community_member (id, community_id, given_name, version) values (?, ?, ?, 0)", id,
                communityId, givenName);
        return id;
    }

    private UUID spouseOf(UUID memberId) {
        return jdbc.queryForObject("select spouse_id from community_member where id = ?", UUID.class, memberId);
    }

    @Test
    void membersCreatedBeforeTheMigrationHaveNoSpouse() {
        UUID community = insertCommunity(1);
        UUID member = insertMember(community, "Ana");

        migrateTo("9");

        assertThat(spouseOf(member)).isNull();
    }

    @Test
    void aSpouseCanBeSet() {
        migrateTo("9");
        UUID community = insertCommunity(1);
        UUID first = insertMember(community, "Ana");
        UUID second = insertMember(community, "Luis");

        jdbc.update("update community_member set spouse_id = ? where id = ?", second, first);

        assertThat(spouseOf(first)).isEqualTo(second);
    }

    @Test
    void twoMembersCannotShareTheSameSpouse() {
        migrateTo("9");
        UUID community = insertCommunity(1);
        UUID first = insertMember(community, "Ana");
        UUID second = insertMember(community, "Eva");
        UUID spouse = insertMember(community, "Luis");
        jdbc.update("update community_member set spouse_id = ? where id = ?", spouse, first);

        assertSqlState(() -> jdbc.update("update community_member set spouse_id = ? where id = ?", spouse, second),
                UNIQUE_VIOLATION);
    }

    @Test
    void aMemberCannotBeItsOwnSpouse() {
        migrateTo("9");
        UUID community = insertCommunity(1);
        UUID member = insertMember(community, "Ana");

        assertSqlState(() -> jdbc.update("update community_member set spouse_id = id where id = ?", member),
                CHECK_VIOLATION);
    }

    @Test
    void deletingAMemberLeavesTheOtherSingle() {
        migrateTo("9");
        UUID community = insertCommunity(1);
        UUID first = insertMember(community, "Ana");
        UUID second = insertMember(community, "Luis");
        jdbc.update("update community_member set spouse_id = ? where id = ?", second, first);
        jdbc.update("update community_member set spouse_id = ? where id = ?", first, second);

        jdbc.update("delete from community_member where id = ?", first);

        assertThat(spouseOf(second)).isNull();
    }

    @Test
    void membersCanStillBeReadAndWrittenWithoutTouchingTheSpouseColumn() {
        migrateTo("9");
        UUID community = insertCommunity(1);
        UUID member = insertMember(community, "Ana");

        jdbc.update("update community_member set given_name = 'Eva', version = version + 1 where id = ?", member);

        assertThat(jdbc.queryForObject("select given_name from community_member where id = ?", String.class,
                member)).isEqualTo("Eva");
        assertThat(spouseOf(member)).isNull();
    }
}
