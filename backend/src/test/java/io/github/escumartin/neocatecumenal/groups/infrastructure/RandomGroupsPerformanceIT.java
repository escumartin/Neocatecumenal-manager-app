package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
