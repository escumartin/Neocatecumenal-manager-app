package io.github.escumartin.neocatecumenal.community.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.UUID;
import java.util.stream.Collectors;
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
class MarriageLogsIT {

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

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Logger rootLogger;
    private Level originalLevel;

    @BeforeEach
    void startCapturing() {
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        originalLevel = rootLogger.getLevel();
        rootLogger.setLevel(Level.DEBUG);
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void stopCapturing() {
        rootLogger.detachAppender(appender);
        appender.stop();
        rootLogger.setLevel(originalLevel);
    }

    private String applicationLogs() {
        return appender.list.stream().filter(event -> event.getLoggerName().startsWith(
                "io.github.escumartin.neocatecumenal"))
                .map(event -> event.getFormattedMessage() + " " + event.getKeyValuePairs() + " "
                        + event.getMDCPropertyMap() + (event.getThrowableProxy() == null ? ""
                                : ThrowableProxyUtil.asString(event.getThrowableProxy())))
                .collect(Collectors.joining("\n"));
    }

    @Test
    void registeringAndUndoingAMarriageLogsNoNamesNoMemberIdsAndNoSpousePair() throws Exception {
        CommunityApiFixture fixture = new CommunityApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        UUID home = fixture.community(1);
        UUID ana = fixture.member(home, "Zenobia", "Quirógrafo");
        UUID luis = fixture.member(home, "Hermenegilda", "Valdemoro");
        String moderator = fixture.bearer(UserRole.MODERATOR, home);
        appender.list.clear();

        mockMvc.perform(put("/api/members/" + ana + "/spouse").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"spouseId\":\"" + luis + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/members/" + ana + "/spouse").header(HttpHeaders.AUTHORIZATION, moderator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"spouseId\":\"" + ana + "\"}"));
        mockMvc.perform(delete("/api/members/" + ana + "/spouse").header(HttpHeaders.AUTHORIZATION, moderator))
                .andExpect(status().isNoContent());

        String logged = applicationLogs();
        assertThat(logged).contains("Matrimonio registrado", "Matrimonio deshecho");
        assertThat(logged).doesNotContain("Zenobia", "Quirógrafo", "Hermenegilda", "Valdemoro");
        assertThat(logged).doesNotContain(ana.toString(), luis.toString(), home.toString());
    }
}
