package io.github.escumartin.neocatecumenal.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.identity.TestUsers;
import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.IssuedSessionToken;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.AccessId;
import io.github.escumartin.neocatecumenal.identity.domain.Community;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityId;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.identity.domain.DisplayName;
import io.github.escumartin.neocatecumenal.identity.domain.PasswordHash;
import io.github.escumartin.neocatecumenal.identity.domain.Session;
import io.github.escumartin.neocatecumenal.identity.domain.User;
import io.github.escumartin.neocatecumenal.identity.domain.UserId;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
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
class NewsPendingStepsWriteTest {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(850000);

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
    private JdbcTemplate jdbc;

    private String bearer;
    private String newsId;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate news, identity_login_pair_throttle, identity_login_ip_throttle, identity_session, "
                + "identity_user, identity_community cascade");
        Community community = communities.save(new Community(new CommunityId(UUID.randomUUID()),
                new CommunityNumber(1)));
        User moderator = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), UserRole.MODERATOR,
                community.id(), new PasswordHash("{argon2}hash"), true, null));
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(moderator.id(), issued.hash(), Instant.now()));
        bearer = "Bearer " + issued.token();
        News published = news.save(News.publish(new NewsId(UUID.randomUUID()),
                new NewsAuthor.CommunityAuthor(new io.github.escumartin.neocatecumenal.news.domain.CommunityId(
                        community.id().value())), new NewsTitle("Notice"), new NewsBody("Body"),
                Instant.now().minusSeconds(60)));
        newsId = published.id().value().toString();
    }

    @Test
    void aModeratorWithPendingStepsCannotPublish() throws Exception {
        mockMvc.perform(post("/api/news").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"T\",\"body\":\"B\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRIVACY_NOTICE_PENDING"));

        assertThat(jdbc.queryForObject("select count(*) from news", Integer.class)).isEqualTo(1);
    }

    @Test
    void aModeratorWithPendingStepsCannotEdit() throws Exception {
        mockMvc.perform(put("/api/news/" + newsId).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"title\":\"Changed\",\"body\":\"B\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRIVACY_NOTICE_PENDING"));

        assertThat(jdbc.queryForObject("select title from news", String.class)).isEqualTo("Notice");
    }

    @Test
    void aModeratorWithPendingStepsCannotDelete() throws Exception {
        mockMvc.perform(delete("/api/news/" + newsId).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRIVACY_NOTICE_PENDING"));

        assertThat(jdbc.queryForObject("select count(*) from news", Integer.class)).isEqualTo(1);
    }

    @Test
    void aModeratorWithPendingStepsStillReadsTheNews() throws Exception {
        mockMvc.perform(get("/api/news").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/news/" + newsId).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
    }
}
