package io.github.escumartin.neocatecumenal.news.infrastructure;

import static io.github.escumartin.neocatecumenal.news.infrastructure.NewsWebFixture.asJson;
import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NewsWriteControllerTest {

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

    private static String createJson(String title, String body) {
        return "{\"title\":\"" + title + "\",\"body\":\"" + body + "\"}";
    }

    private static String updateJson(long version, String title, String body) {
        return "{\"version\":" + version + ",\"title\":\"" + title + "\",\"body\":\"" + body + "\"}";
    }

    private int newsCount() {
        return jdbc.queryForObject("select count(*) from news", Integer.class);
    }

    @Test
    void visitorsAreUnauthorizedOnEveryWrite() throws Exception {
        News existing = fixture.communityNews(fixture.communityA);

        mockMvc.perform(post("/api/news").contentType("application/json").content(createJson("T", "B")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/news/" + existing.id().value()).contentType("application/json")
                .content(updateJson(0, "T", "B"))).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/news/" + existing.id().value())).andExpect(status().isUnauthorized());
    }

    @Test
    void registeredUsersAreForbiddenOnEveryWrite() throws Exception {
        News existing = fixture.communityNews(fixture.communityA);

        mockMvc.perform(asJson(post("/api/news"), fixture.registeredA, createJson("T", "B")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(asJson(put("/api/news/" + existing.id().value()), fixture.registeredA,
                updateJson(0, "T", "B"))).andExpect(status().isForbidden());
        mockMvc.perform(asJson(delete("/api/news/" + existing.id().value()), fixture.registeredA, ""))
                .andExpect(status().isForbidden());
        assertThat(newsCount()).isEqualTo(1);
    }

    @Test
    void aModeratorPublishesInTheirOwnCommunityByDefault() throws Exception {
        var created = mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("Notice", "Line one\\nLine two")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.title").value("Notice"))
                .andExpect(jsonPath("$.body").value("Line one\nLine two"))
                .andExpect(jsonPath("$.author.kind").value("COMMUNITY"))
                .andExpect(jsonPath("$.author.communityNumber").value(1))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.editedAt").doesNotExist())
                .andExpect(jsonPath("$.canManage").value(true))
                .andReturn().getResponse();

        var id = com.jayway.jsonpath.JsonPath.<String>read(created.getContentAsString(), "$.id");
        assertThat(created.getHeader(HttpHeaders.LOCATION)).isEqualTo("/api/news/" + id);

        mockMvc.perform(get("/api/news")).andExpect(jsonPath("$.items[0].title").value("Notice"));
    }

    @Test
    void aModeratorMayNameTheirOwnCommunity() throws Exception {
        String json = "{\"title\":\"Notice\",\"body\":\"Body\",\"authorKind\":\"COMMUNITY\",\"communityId\":\""
                + fixture.communityA.id().value() + "\"}";

        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, json)).andExpect(status().isCreated());
    }

    @Test
    void aModeratorPublishingAsParishOrForAnotherCommunityIsForbiddenBeforeValidation() throws Exception {
        String parish = "{\"title\":\"\",\"body\":\"Body\",\"authorKind\":\"PARISH\"}";
        String other = "{\"title\":\"\",\"body\":\"Body\",\"communityId\":\"" + fixture.communityB.id().value()
                + "\"}";

        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, parish)).andExpect(status().isForbidden());
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, other)).andExpect(status().isForbidden());
        assertThat(newsCount()).isZero();
    }

    @Test
    void aModeratorEditsTheirOwnNewsAndItShowsAsEdited() throws Exception {
        News own = fixture.communityNews(fixture.communityA);

        mockMvc.perform(asJson(put("/api/news/" + own.id().value()), fixture.moderatorA,
                        updateJson(0, "New title", "New body")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.editedAt").isNotEmpty())
                .andExpect(jsonPath("$.author.communityNumber").value(1));
    }

    @Test
    void aModeratorDeletesTheirOwnNewsForGood() throws Exception {
        News own = fixture.communityNews(fixture.communityA);

        mockMvc.perform(asJson(delete("/api/news/" + own.id().value()), fixture.moderatorA, ""))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/news/" + own.id().value())).andExpect(status().isNotFound());
    }

    @Test
    void aModeratorCannotTouchTheNewsOfAnotherCommunityOrOfTheParish() throws Exception {
        News other = fixture.communityNews(fixture.communityB);
        News parish = fixture.parishNews();

        for (News target : new News[] {other, parish}) {
            mockMvc.perform(asJson(put("/api/news/" + target.id().value()), fixture.moderatorA,
                    updateJson(0, "T", "B"))).andExpect(status().isForbidden());
            mockMvc.perform(asJson(delete("/api/news/" + target.id().value()), fixture.moderatorA, ""))
                    .andExpect(status().isForbidden());
        }
        assertThat(newsCount()).isEqualTo(2);
    }

    @Test
    void textFailuresAreReportedByFieldAndCode() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("", "Body")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("title"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("   ", "Body")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("x".repeat(121), "Body")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("title"))
                .andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("Title", "x".repeat(4001))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("body"))
                .andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
        assertThat(newsCount()).isZero();
    }

    @Test
    void theTitleAndBodyLimitsAreAcceptedAtTheBoundary() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA,
                createJson("x".repeat(120), "y".repeat(4000)))).andExpect(status().isCreated());
    }

    @Test
    void theTransportCapsRejectOversizedPayloads() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("x".repeat(481), "Body")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("title"));
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, createJson("Title", "x".repeat(16001))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("body"));
    }

    @Test
    void aMissingTitleIsRejected() throws Exception {
        mockMvc.perform(asJson(post("/api/news"), fixture.moderatorA, "{\"body\":\"Body\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("title"));
    }

    @Test
    void editingAnUnknownNewsItemAnswersNotFound() throws Exception {
        mockMvc.perform(asJson(put("/api/news/" + UUID.randomUUID()), fixture.moderatorA, updateJson(0, "T", "B")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(asJson(delete("/api/news/" + UUID.randomUUID()), fixture.moderatorA, ""))
                .andExpect(status().isNotFound());
    }

    @Test
    void aStaleVersionAnswersConflict() throws Exception {
        News own = fixture.communityNews(fixture.communityA);
        mockMvc.perform(asJson(put("/api/news/" + own.id().value()), fixture.moderatorA, updateJson(0, "One", "B")))
                .andExpect(status().isOk());

        mockMvc.perform(asJson(put("/api/news/" + own.id().value()), fixture.moderatorA, updateJson(0, "Two", "B")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void forbiddenComesBeforeValidationOnEdit() throws Exception {
        News other = fixture.communityNews(fixture.communityB);

        mockMvc.perform(asJson(put("/api/news/" + other.id().value()), fixture.moderatorA, updateJson(9, "", "B")))
                .andExpect(status().isForbidden());
    }

    @Test
    void validationComesBeforeConflictOnEdit() throws Exception {
        News own = fixture.communityNews(fixture.communityA);

        mockMvc.perform(asJson(put("/api/news/" + own.id().value()), fixture.moderatorA, updateJson(9, "", "B")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void anAdministratorWithoutCommunityOnAParishAuthorIsRejectedAsNotAllowed() throws Exception {
        String json = "{\"title\":\"T\",\"body\":\"B\",\"authorKind\":\"PARISH\",\"communityId\":\""
                + fixture.communityA.id().value() + "\"}";

        mockMvc.perform(asJson(post("/api/news"), fixture.administrator, json))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("FIELD_NOT_ALLOWED"));
    }

    @Test
    void theSessionHeaderIsRequiredForWrites() throws Exception {
        mockMvc.perform(post("/api/news").header(HttpHeaders.AUTHORIZATION, "Bearer unknown")
                .contentType("application/json").content(createJson("T", "B"))).andExpect(status().isUnauthorized());
    }
}
