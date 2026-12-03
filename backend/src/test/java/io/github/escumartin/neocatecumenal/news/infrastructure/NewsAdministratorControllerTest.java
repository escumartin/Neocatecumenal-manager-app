package io.github.escumartin.neocatecumenal.news.infrastructure;

import static io.github.escumartin.neocatecumenal.news.infrastructure.NewsWebFixture.asJson;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.News;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NewsAdministratorControllerTest {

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

    private NewsWebFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new NewsWebFixture(users, communities, sessions, tokens, news, jdbc);
        fixture.reset();
    }

    private String communityJson(String title, UUID community) {
        return "{\"title\":\"" + title + "\",\"body\":\"Body\",\"authorKind\":\"COMMUNITY\",\"communityId\":\""
                + community + "\"}";
    }

    @Test
    void anAdministratorPublishesAsTheParish() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.administrator,
                        "{\"title\":\"Notice\",\"body\":\"Body\",\"authorKind\":\"PARISH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.kind").value("PARISH"))
                .andExpect(jsonPath("$.canManage").value(true));
    }

    @Test
    void anAdministratorPublishesAsAnyCommunity() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.administrator,
                        communityJson("Notice", fixture.communityB.id().value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.kind").value("COMMUNITY"))
                .andExpect(jsonPath("$.author.communityNumber").value(2))
                .andExpect(jsonPath("$.author.communityId").value(fixture.communityB.id().value().toString()));
    }

    @Test
    void aCommunityAuthorWithoutCommunityIsRejected() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.administrator,
                        "{\"title\":\"T\",\"body\":\"B\",\"authorKind\":\"COMMUNITY\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMUNITY_REQUIRED"));
        mockMvc.perform(asJson(post("/api/news"), fixture.administrator, "{\"title\":\"T\",\"body\":\"B\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].code").value("COMMUNITY_REQUIRED"));
    }

    @Test
    void aParishAuthorWithACommunityIsRejected() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.administrator,
                        "{\"title\":\"T\",\"body\":\"B\",\"authorKind\":\"PARISH\",\"communityId\":\""
                                + fixture.communityA.id().value() + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].code").value("FIELD_NOT_ALLOWED"));
    }

    @Test
    void anUnknownCommunityIsRejected() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.administrator, communityJson("T", UUID.randomUUID())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMUNITY_NOT_FOUND"));
    }

    @Test
    void aDeactivatedCommunityIsRejected() throws Exception {
        jdbc.update("update identity_community set active = false where id = ?",
                fixture.communityB.id().value());

        mockMvc.perform(asJson(post("/api/news"), fixture.administrator,
                        communityJson("T", fixture.communityB.id().value())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].code").value("COMMUNITY_DEACTIVATED"));
    }

    @Test
    void anAdministratorEditsAndDeletesTheNewsOfAnyAuthor() throws Exception {
        News ofA = fixture.communityNews(fixture.communityA);
        News ofB = fixture.communityNews(fixture.communityB);
        News parish = fixture.parishNews();

        for (News target : new News[] {ofA, ofB, parish}) {
            mockMvc.perform(asJson(put("/api/news/" + target.id().value()), fixture.administrator,
                            "{\"version\":0,\"title\":\"Edited\",\"body\":\"Body\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Edited"))
                    .andExpect(jsonPath("$.version").value(1));
            mockMvc.perform(asJson(delete("/api/news/" + target.id().value()), fixture.administrator, ""))
                    .andExpect(status().isNoContent());
        }

        mockMvc.perform(get("/api/news")).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void editingKeepsTheAuthor() throws Exception {
        News ofB = fixture.communityNews(fixture.communityB);

        mockMvc.perform(asJson(put("/api/news/" + ofB.id().value()), fixture.administrator,
                        "{\"version\":0,\"title\":\"Edited\",\"body\":\"Body\"}"))
                .andExpect(jsonPath("$.author.communityNumber").value(2));
    }

    @Test
    void theAuthorFiltersCombineAndKeepTheNewestFirst() throws Exception {
        fixture.parishNews();
        News firstOfA = fixture.communityNews(fixture.communityA);
        News secondOfA = fixture.communityNews(fixture.communityA);
        fixture.communityNews(fixture.communityB);

        mockMvc.perform(get("/api/news?authorKind=PARISH"))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].author.kind").value("PARISH"));
        mockMvc.perform(get("/api/news?authorKind=COMMUNITY&authorCommunityId="
                        + fixture.communityA.id().value()))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].id").value(secondOfA.id().value().toString()))
                .andExpect(jsonPath("$.items[1].id").value(firstOfA.id().value().toString()));
        mockMvc.perform(get("/api/news?authorKind=COMMUNITY&authorCommunityId="
                        + fixture.communityB.id().value()).param("size", "1"))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalItems").value(1));
    }
}
