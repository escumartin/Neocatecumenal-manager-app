package io.github.escumartin.neocatecumenal.news.infrastructure;

import static io.github.escumartin.neocatecumenal.FlywayTestSupport.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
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
class NewsSchemaMigrationIT {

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
    }

    private static void migrateTo(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target(target).load()
                .migrate();
    }

    private void insertNews(String title, String body, String publishedAt, String editedAt, UUID authorCommunity) {
        jdbc.update("""
                insert into news (id, author_community_id, title, body, published_at, edited_at, version)
                values (?, ?, ?, ?, ?::timestamptz, ?::timestamptz, 0)
                """, UUID.randomUUID(), authorCommunity, title, body, publishedAt, editedAt);
    }

    private int count() {
        return jdbc.queryForObject("select count(*) from news", Integer.class);
    }

    @Test
    void storesAParishNewsWithoutAuthorCommunity() {
        migrateTo("14");

        insertNews("Notice", "Text", "2030-05-10T08:00:00Z", null, null);

        assertThat(count()).isEqualTo(1);
    }

    @Test
    void storesACommunityNews() {
        migrateTo("14");

        insertNews("Notice", "Text", "2030-05-10T08:00:00Z", "2030-05-11T08:00:00Z", UUID.randomUUID());

        assertThat(count()).isEqualTo(1);
    }

    @Test
    void rejectsABlankTitle() {
        migrateTo("14");

        assertSqlState(() -> insertNews("   ", "Text", "2030-05-10T08:00:00Z", null, null), CHECK_VIOLATION);
    }

    @Test
    void rejectsAnEmptyTitle() {
        migrateTo("14");

        assertSqlState(() -> insertNews("", "Text", "2030-05-10T08:00:00Z", null, null), CHECK_VIOLATION);
    }

    @Test
    void rejectsABlankBody() {
        migrateTo("14");

        assertSqlState(() -> insertNews("Notice", "   ", "2030-05-10T08:00:00Z", null, null), CHECK_VIOLATION);
    }

    @Test
    void rejectsAnEmptyBody() {
        migrateTo("14");

        assertSqlState(() -> insertNews("Notice", "", "2030-05-10T08:00:00Z", null, null), CHECK_VIOLATION);
    }

    @Test
    void rejectsAnEditionBeforeThePublication() {
        migrateTo("14");

        assertSqlState(() -> insertNews("Notice", "Text", "2030-05-10T08:00:00Z", "2030-05-10T07:59:59Z", null),
                CHECK_VIOLATION);
    }

    @Test
    void acceptsAnEditionAtTheSameInstantAsThePublication() {
        migrateTo("14");

        insertNews("Notice", "Text", "2030-05-10T08:00:00Z", "2030-05-10T08:00:00Z", null);

        assertThat(count()).isEqualTo(1);
    }

    @Test
    void createsBothIndexes() {
        migrateTo("14");

        List<String> indexes = jdbc.queryForList(
                "select indexname from pg_indexes where tablename = 'news' and indexname like 'idx_news_%'",
                String.class);

        assertThat(indexes).containsExactlyInAnyOrder("idx_news_published", "idx_news_author_published");
    }

    @Test
    void hasNoUserColumn() {
        migrateTo("14");

        List<String> columns = jdbc.queryForList(
                "select column_name from information_schema.columns where table_name = 'news'", String.class);

        assertThat(columns).containsExactlyInAnyOrder("id", "author_community_id", "title", "body", "published_at",
                "edited_at", "version");
    }

    @Test
    void doesNotTouchTheExistingModelWhenApplied() {
        migrateTo("13");
        UUID community = UUID.randomUUID();
        jdbc.update("insert into community (id, number, status, version) values (?, 1, 'ACTIVE', 0)", community);

        migrateTo("14");

        assertThat(jdbc.queryForObject("select count(*) from community where id = ?", Integer.class, community))
                .isEqualTo(1);
        jdbc.update("insert into community (id, number, status, version) values (?, 2, 'ACTIVE', 0)",
                UUID.randomUUID());
        assertThat(jdbc.queryForObject("select count(*) from community", Integer.class)).isEqualTo(2);
    }

    @Test
    void theExistingModelWorksWithoutTheMigration() {
        migrateTo("13");

        jdbc.update("insert into community (id, number, status, version) values (?, 1, 'ACTIVE', 0)",
                UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from community", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select to_regclass('news') is null", Boolean.class)).isTrue();
    }
}
