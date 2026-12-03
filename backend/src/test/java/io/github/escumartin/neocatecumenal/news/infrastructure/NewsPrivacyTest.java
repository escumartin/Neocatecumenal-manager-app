package io.github.escumartin.neocatecumenal.news.infrastructure;

import static io.github.escumartin.neocatecumenal.news.infrastructure.NewsWebFixture.asJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.Community;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.news.application.port.in.PurgeExpiredNews;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NewsPrivacyTest {

    private static final String SECRET_TITLE = "PrivacyProbeTitle";
    private static final String SECRET_BODY = "PrivacyProbeBody";
    private static final String USER_NAME = "Test Person";
    private static final List<String> FORBIDDEN_FIELDS = List.of("userId", "createdBy", "editedBy");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private CommunityRepository communities;

    @Autowired
    private SessionRepository sessions;

    @Autowired
    private SessionTokenIssuer tokens;

    @Autowired
    private NewsRepository news;

    @Autowired
    private PurgeExpiredNews purge;

    @Autowired
    private JdbcTemplate jdbc;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final List<String> responses = new ArrayList<>();
    private Logger rootLogger;
    private NewsWebFixture fixture;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate community_contact_consent, community_member, community cascade");
        fixture = new NewsWebFixture(users, communities, sessions, tokens, news, jdbc);
        fixture.reset();
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(appender);
        appender.stop();
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        String content = mockMvc.perform(request).andReturn().getResponse().getContentAsString();
        responses.add(content);
        return content;
    }

    private static String json(String title, String text) {
        return "{\"title\":\"" + title + "\",\"body\":\"" + text + "\"}";
    }

    private static String update(long version, String title, String text) {
        return "{\"version\":" + version + ",\"title\":\"" + title + "\",\"body\":\"" + text + "\"}";
    }

    private List<String> logText() {
        List<String> text = new ArrayList<>();
        for (ILoggingEvent event : appender.list) {
            text.add(event.getFormattedMessage());
            if (event.getKeyValuePairs() != null) {
                event.getKeyValuePairs().forEach(pair -> text.add(pair.key + "=" + pair.value));
            }
            if (event.getThrowableProxy() != null) {
                text.add(String.valueOf(event.getThrowableProxy().getMessage()));
            }
        }
        return text;
    }

    private void everyOperationForEveryRole() throws Exception {
        News existing = fixture.communityNews(fixture.communityA);
        News parish = fixture.parishNews();
        for (String bearer : new String[] {null, fixture.registeredA, fixture.moderatorA, fixture.moderatorB,
                fixture.administrator}) {
            for (String path : new String[] {"/api/news", "/api/news?page=0&size=5", "/api/news/" + existing.id().value(),
                    "/api/news/" + parish.id().value(), "/api/news/" + UUID.randomUUID()}) {
                MockHttpServletRequestBuilder request = get(path);
                body(bearer == null ? request : request.header(HttpHeaders.AUTHORIZATION, bearer));
            }
        }
        String created = body(asJson(post("/api/news"), fixture.moderatorA, json(SECRET_TITLE, SECRET_BODY)));
        String id = JsonPath.read(created, "$.id");
        long version = ((Number) JsonPath.read(created, "$.version")).longValue();
        body(asJson(put("/api/news/" + id), fixture.moderatorA, update(version, SECRET_TITLE + "2", SECRET_BODY + "2")));
        body(asJson(put("/api/news/" + id), fixture.moderatorA, update(version, SECRET_TITLE + "3", SECRET_BODY + "3")));
        body(asJson(post("/api/news"), fixture.administrator,
                "{\"title\":\"" + SECRET_TITLE + "\",\"body\":\"" + SECRET_BODY + "\",\"authorKind\":\"PARISH\"}"));
        body(asJson(post("/api/news"), fixture.moderatorA, json("", SECRET_BODY)));
        body(asJson(post("/api/news"), fixture.registeredA, json(SECRET_TITLE, SECRET_BODY)));
        body(asJson(put("/api/news/" + parish.id().value()), fixture.moderatorA, update(0, SECRET_TITLE, SECRET_BODY)));
        body(asJson(delete("/api/news/" + parish.id().value()), fixture.moderatorA, ""));
        body(asJson(delete("/api/news/" + UUID.randomUUID()), fixture.moderatorA, ""));
        body(asJson(delete("/api/news/" + id), fixture.moderatorA, ""));
    }

    private void purgeAndCascade() throws Exception {
        news.save(News.publish(new NewsId(UUID.randomUUID()), new NewsAuthor.Parish(), new NewsTitle(SECRET_TITLE),
                new NewsBody(SECRET_BODY), Instant.now().minus(800, ChronoUnit.DAYS)));
        purge.purge();
        Community doomed = communities.save(new Community(
                new io.github.escumartin.neocatecumenal.identity.domain.CommunityId(UUID.randomUUID()),
                new CommunityNumber(5)));
        jdbc.update("insert into community (id, number, status, version) values (?, 5, 'ACTIVE', 0)",
                doomed.id().value());
        news.save(News.publish(new NewsId(UUID.randomUUID()), new NewsAuthor.CommunityAuthor(
                fixture.newsCommunity(doomed)), new NewsTitle(SECRET_TITLE), new NewsBody(SECRET_BODY), Instant.now()));
        mockMvc.perform(delete("/api/communities/" + doomed.id().value()).header(HttpHeaders.AUTHORIZATION,
                fixture.administrator));
    }

    @Test
    void noResponseOfAnyOperationOrRoleExposesUsersOrTheirAuthorship() throws Exception {
        everyOperationForEveryRole();

        assertThat(responses).isNotEmpty();
        assertThat(responses).allSatisfy(content -> {
            FORBIDDEN_FIELDS.forEach(field -> assertThat(content).doesNotContain(field));
            assertThat(content).doesNotContain(USER_NAME);
        });
    }

    @Test
    void noResponseContainsTheIdentifierOfAnyUser() throws Exception {
        everyOperationForEveryRole();

        List<String> userIds = jdbc.queryForList("select id::text from identity_user", String.class);

        assertThat(userIds).isNotEmpty();
        assertThat(responses).allSatisfy(content -> userIds.forEach(id -> assertThat(content).doesNotContain(id)));
    }

    @Test
    void theLogsOfPublicationEditionDeletionAndErrorsNeverContainTheTitleOrTheBody() throws Exception {
        everyOperationForEveryRole();

        assertThat(appender.list).isNotEmpty();
        assertThat(logText()).allSatisfy(line -> assertThat(line).doesNotContain(SECRET_TITLE).doesNotContain(SECRET_BODY));
    }

    @Test
    void theLogsOfThePurgeAndTheCascadeNeverContainTheTitleOrTheBody() throws Exception {
        purgeAndCascade();

        assertThat(appender.list).isNotEmpty();
        assertThat(logText()).allSatisfy(line -> assertThat(line).doesNotContain(SECRET_TITLE).doesNotContain(SECRET_BODY));
    }

    @Test
    void theLogsNeverContainUserNamesOrUserIdentifiers() throws Exception {
        everyOperationForEveryRole();
        purgeAndCascade();
        List<String> userIds = jdbc.queryForList("select id::text from identity_user", String.class);

        assertThat(logText()).allSatisfy(line -> {
            assertThat(line).doesNotContain(USER_NAME);
            userIds.forEach(id -> assertThat(line).doesNotContain(id));
        });
    }
}
