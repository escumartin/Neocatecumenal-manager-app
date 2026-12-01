package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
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
class NoPersonalDataInLogsIT {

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

    private final ConcurrentAppender appender = new ConcurrentAppender();
    private Logger rootLogger;
    private static final class ConcurrentAppender extends AppenderBase<ILoggingEvent> {

        private final List<ILoggingEvent> list = new CopyOnWriteArrayList<>();

        @Override
        protected void append(ILoggingEvent event) {
            event.getThrowableProxy();
            list.add(event);
        }
    }

    private final Map<Logger, Level> originalLevels = new HashMap<>();

    private void capture(String name, Level level) {
        Logger logger = (Logger) LoggerFactory.getLogger(name);
        originalLevels.put(logger, logger.getLevel());
        logger.setLevel(level);
    }

    @BeforeEach
    void startCapturing() {
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        capture(org.slf4j.Logger.ROOT_LOGGER_NAME, Level.DEBUG);
        capture("io.github.escumartin.neocatecumenal.groups", Level.TRACE);
        capture("org.springframework.web", Level.DEBUG);
        capture("org.apache", Level.DEBUG);
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void stopCapturing() {
        rootLogger.detachAppender(appender);
        appender.stop();
        originalLevels.forEach(Logger::setLevel);
    }

    private static final List<String> FRAMEWORK_DEBUG_LOGGERS = List.of("org.hibernate",
            "org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor");

    private String everythingLogged() {
        return render(appender.list.stream());
    }

    private String loggedByApplicationCode() {
        return render(appender.list.stream().filter(event -> FRAMEWORK_DEBUG_LOGGERS.stream()
                .noneMatch(event.getLoggerName()::startsWith)));
    }

    private String loggedByProjectLoggers() {
        return render(appender.list.stream().filter(event -> event.getLoggerName()
                .startsWith("io.github.escumartin.neocatecumenal")));
    }

    private static String render(Stream<ILoggingEvent> events) {
        return events.map(event -> event.getFormattedMessage() + " " + event.getKeyValuePairs()
                + " " + event.getMDCPropertyMap() + " " + event.getLoggerName()
                + (event.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(event.getThrowableProxy())))
                .collect(Collectors.joining("\n"));
    }

    @Test
    void drawsAndTheirFailuresLogNoNamesNoGroupCountAndNoIds() throws Exception {
        GroupsApiFixture fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        UUID home = fixture.community(1);
        UUID away = fixture.community(2);
        UUID closed = fixture.deactivatedCommunity(3);
        fixture.member(home, "Zenobia", "Quirógrafo");
        fixture.member(home, "Hermenegilda", "Valdemoro");
        String registered = fixture.bearer(UserRole.REGISTERED, home);
        String administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
        appender.list.clear();

        send(registered, "{\"groupCount\":7}");
        send(registered, "{\"groupCount\":99}");
        send(registered, "{}");
        send(registered, "{\"groupCount\":7,\"communityId\":\"" + away + "\"}");
        send(administrator, "{\"groupCount\":7,\"communityId\":\"" + closed + "\"}");
        send(administrator, "{\"groupCount\":7,\"communityId\":\"" + UUID.randomUUID() + "\"}");
        send(administrator, "{\"groupCount\":7}");

        String logged = loggedByApplicationCode();
        assertThat(appender.list).isNotEmpty();
        assertThat(everythingLogged()).doesNotContain("Zenobia", "Quirógrafo", "Hermenegilda", "Valdemoro");
        assertThat(logged).doesNotContain(home.toString(), away.toString(), closed.toString());
        assertThat(logged).doesNotContainPattern("groupCount.{0,5}(7|99)");
        assertThat(List.of("groupCount\":7", "groupCount=7", "groupCount=99")).noneMatch(logged::contains);
    }

    @Test
    void markingADrawLogsNeitherTheTokenNorNamesNorIds() throws Exception {
        GroupsApiFixture fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        UUID home = fixture.community(1);
        fixture.member(home, "Zenobia", "Quirógrafo");
        fixture.member(home, "Hermenegilda", "Valdemoro");
        String moderator = fixture.bearer(UserRole.MODERATOR, home);
        appender.list.clear();

        String body = mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"groupCount\":2}")).andReturn().getResponse()
                .getContentAsString();
        String token = JsonPath.read(body, "$.drawToken");
        mockMvc.perform(post("/api/random-groups/used").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"drawToken\":\"" + token + "\"}"));
        mockMvc.perform(post("/api/random-groups/used").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"drawToken\":\"" + token + "\"}"));

        String informative = render(appender.list.stream().filter(event -> event.getLevel().isGreaterOrEqual(
                Level.INFO)));
        assertThat(appender.list).isNotEmpty();
        assertThat(informative).contains("Reparto marcado como usado");
        assertThat(informative).doesNotContain("Zenobia", "Quirógrafo", "Hermenegilda", "Valdemoro");
        assertThat(loggedByApplicationCode()).doesNotContain(token, "Zenobia", "Hermenegilda");
        assertThat(informative).contains(home.toString());
    }

    @Test
    void historyOperationsLogNoNamesNoMemberIdsNoSpousePairsAndNoRecords() throws Exception {
        GroupsApiFixture fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        UUID home = fixture.community(1);
        UUID zenobia = fixture.member(home, "Zenobia", "Quirógrafo");
        UUID hermenegilda = fixture.member(home, "Hermenegilda", "Valdemoro");
        UUID anselmo = fixture.member(home, "Anselmo", "Cañizares");
        UUID eulalia = fixture.member(home, "Eulalia", "Bermúdez");
        String administrator = fixture.bearer(UserRole.ADMINISTRATOR, home);
        String moderator = fixture.bearer(UserRole.MODERATOR, home);
        UUID extra = fixture.usedDraw(home, Instant.parse("2026-01-01T10:00:00Z"), 2,
                Map.of(zenobia, 1, anselmo, 2, eulalia, 2));
        appender.list.clear();

        mockMvc.perform(put("/api/members/" + zenobia + "/spouse").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"spouseId\":\"" + hermenegilda + "\"}"));
        String body = mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"groupCount\":2}")).andReturn().getResponse()
                .getContentAsString();
        String token = JsonPath.read(body, "$.drawToken");
        String marked = mockMvc.perform(post("/api/random-groups/used").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"drawToken\":\"" + token + "\"}"))
                .andReturn().getResponse().getContentAsString();
        UUID markedId = UUID.fromString(JsonPath.read(marked, "$.id"));
        mockMvc.perform(get("/api/random-groups/used").header(HttpHeaders.AUTHORIZATION, moderator));
        mockMvc.perform(get("/api/members/" + zenobia + "/used-random-groups").header(HttpHeaders.AUTHORIZATION,
                moderator));
        mockMvc.perform(delete("/api/random-groups/used/" + markedId).header(HttpHeaders.AUTHORIZATION, moderator));
        mockMvc.perform(delete("/api/members/" + zenobia).header(HttpHeaders.AUTHORIZATION, administrator));

        String logged = loggedByProjectLoggers();
        assertThat(appender.list).isNotEmpty();
        assertThat(loggedByApplicationCode()).doesNotContain("Zenobia", "Quirógrafo", "Hermenegilda", "Valdemoro",
                "Anselmo", "Cañizares", "Eulalia", "Bermúdez");
        assertThat(logged).doesNotContain(zenobia.toString(), hermenegilda.toString(), anselmo.toString(),
                eulalia.toString(), extra.toString(), token);
        assertThat(logged).contains(home.toString(), markedId.toString());
        assertThat(logged).contains("Reparto marcado como usado", "Reparto usado borrado",
                "Hermano borrado quitado del historial de repartos");
    }

    private void send(String bearer, String body) throws Exception {
        mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
