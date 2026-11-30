package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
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

    private void send(String bearer, String body) throws Exception {
        mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
