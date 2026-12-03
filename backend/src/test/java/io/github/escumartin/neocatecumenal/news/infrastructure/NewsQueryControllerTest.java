package io.github.escumartin.neocatecumenal.news.infrastructure;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import io.github.escumartin.neocatecumenal.identity.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.identity.domain.DisplayName;
import io.github.escumartin.neocatecumenal.identity.domain.PasswordHash;
import io.github.escumartin.neocatecumenal.identity.domain.PrivacyConsent;
import io.github.escumartin.neocatecumenal.identity.domain.Session;
import io.github.escumartin.neocatecumenal.identity.domain.User;
import io.github.escumartin.neocatecumenal.identity.domain.UserId;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Duration;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NewsQueryControllerTest {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(700000);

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

    private Community communityOne;
    private Community communityTwo;
    private Instant now;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate news, identity_login_pair_throttle, identity_login_ip_throttle, identity_session, "
                + "identity_user, identity_community cascade");
        communityOne = communities.save(new Community(new io.github.escumartin.neocatecumenal.identity.domain
                .CommunityId(UUID.randomUUID()), new CommunityNumber(1)));
        communityTwo = communities.save(new Community(new io.github.escumartin.neocatecumenal.identity.domain
                .CommunityId(UUID.randomUUID()), new CommunityNumber(2)));
        now = Instant.now();
    }

    private CommunityId newsCommunity(Community community) {
        return new CommunityId(community.id().value());
    }

    private News publish(NewsAuthor author, String title, String body, Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle(title),
                new NewsBody(body), at));
    }

    private NewsAuthor byCommunity(Community community) {
        return new NewsAuthor.CommunityAuthor(newsCommunity(community));
    }

    private String bearerFor(UserRole role, Community community) {
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), role, community.id(),
                new PasswordHash("{argon2}hash"), false, new PrivacyConsent("v1", Instant.now())));
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(user.id(), issued.hash(), Instant.now()));
        return "Bearer " + issued.token();
    }

    private static final String EXPIRED_TOKEN = "expired-news-token";

    private String expiredBearer() {
        Instant longAgo = Instant.now().minus(Duration.ofDays(31));
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), UserRole.MODERATOR,
                communityOne.id(), new PasswordHash("{argon2}hash"), false,
                new PrivacyConsent("v1", Instant.now())));
        sessions.save(new Session(UUID.randomUUID(), user.id(), tokens.hash(EXPIRED_TOKEN), longAgo,
                longAgo));
        return "Bearer " + EXPIRED_TOKEN;
    }

    private MockHttpServletRequestBuilder list(String query) {
        return get("/api/news" + query);
    }

    @Test
    void anonymousVisitorsSeeTheNewestNewsFirstWithAuthorLabels() throws Exception {
        publish(new NewsAuthor.Parish(), "Parish notice", "Body one", now.minusSeconds(300));
        publish(byCommunity(communityTwo), "Community notice", "Body two", now.minusSeconds(100));

        mockMvc.perform(list(""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].title").value("Community notice"))
                .andExpect(jsonPath("$.items[0].excerpt").value("Body two"))
                .andExpect(jsonPath("$.items[0].author.kind").value("COMMUNITY"))
                .andExpect(jsonPath("$.items[0].author.communityNumber").value(2))
                .andExpect(jsonPath("$.items[0].author.communityId").value(communityTwo.id().value().toString()))
                .andExpect(jsonPath("$.items[0].canManage").value(false))
                .andExpect(jsonPath("$.items[1].title").value("Parish notice"))
                .andExpect(jsonPath("$.items[1].author.kind").value("PARISH"))
                .andExpect(jsonPath("$.items[1].author.communityId").doesNotExist())
                .andExpect(jsonPath("$.items[1].author.communityNumber").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void anExpiredTokenIsTreatedAsAnonymous() throws Exception {
        publish(byCommunity(communityOne), "Notice", "Body", now.minusSeconds(60));

        mockMvc.perform(list("").header(HttpHeaders.AUTHORIZATION, expiredBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].canManage").value(false));
    }

    @Test
    void aRegisteredSessionSeesTheListWithoutManagement() throws Exception {
        publish(byCommunity(communityOne), "Notice", "Body", now.minusSeconds(60));

        mockMvc.perform(list("").header(HttpHeaders.AUTHORIZATION, bearerFor(UserRole.REGISTERED, communityOne)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].canManage").value(false));
    }

    @Test
    void aModeratorSeesCanManageOnlyOnTheNewsOfTheirCommunity() throws Exception {
        publish(byCommunity(communityOne), "Mine", "Body", now.minusSeconds(60));
        publish(byCommunity(communityTwo), "Theirs", "Body", now.minusSeconds(120));
        publish(new NewsAuthor.Parish(), "Parish", "Body", now.minusSeconds(180));

        mockMvc.perform(list("").header(HttpHeaders.AUTHORIZATION, bearerFor(UserRole.MODERATOR, communityOne)))
                .andExpect(jsonPath("$.items[0].canManage").value(true))
                .andExpect(jsonPath("$.items[1].canManage").value(false))
                .andExpect(jsonPath("$.items[2].canManage").value(false));
    }

    @Test
    void anAdministratorSeesCanManageOnEveryNewsItem() throws Exception {
        publish(byCommunity(communityTwo), "Theirs", "Body", now.minusSeconds(120));
        publish(new NewsAuthor.Parish(), "Parish", "Body", now.minusSeconds(180));

        mockMvc.perform(list("").header(HttpHeaders.AUTHORIZATION,
                        bearerFor(UserRole.ADMINISTRATOR, communityOne)))
                .andExpect(jsonPath("$.items[0].canManage").value(true))
                .andExpect(jsonPath("$.items[1].canManage").value(true));
    }

    @Test
    void paginatesWithTheTotalNumberOfItems() throws Exception {
        for (int index = 0; index < 3; index++) {
            publish(new NewsAuthor.Parish(), "News " + index, "Body", now.minusSeconds(60L * (index + 1)));
        }

        mockMvc.perform(list("?page=1&size=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title").value("News 2"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalItems").value(3));
    }

    @Test
    void filtersByParishOrByCommunity() throws Exception {
        publish(new NewsAuthor.Parish(), "Parish", "Body", now.minusSeconds(180));
        publish(byCommunity(communityOne), "One", "Body", now.minusSeconds(120));
        publish(byCommunity(communityTwo), "Two", "Body", now.minusSeconds(60));

        mockMvc.perform(list("?authorKind=PARISH"))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title").value("Parish"));
        mockMvc.perform(list("?authorKind=COMMUNITY&authorCommunityId=" + communityOne.id().value()))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title").value("One"));
    }

    @Test
    void anUnknownCommunityFilterReturnsAnEmptyPage() throws Exception {
        publish(byCommunity(communityOne), "One", "Body", now.minusSeconds(60));

        mockMvc.perform(list("?authorKind=COMMUNITY&authorCommunityId=" + UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void aSizeAboveTwentyIsRejected() throws Exception {
        mockMvc.perform(list("?size=21"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void aCommunityFilterWithoutIdIsRejected() throws Exception {
        mockMvc.perform(list("?authorKind=COMMUNITY"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("authorCommunityId"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMUNITY_REQUIRED"));
    }

    @Test
    void aCommunityIdWithoutTheCommunityKindIsRejected() throws Exception {
        mockMvc.perform(list("?authorCommunityId=" + communityOne.id().value()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].field").value("authorCommunityId"))
                .andExpect(jsonPath("$.errors[0].code").value("FIELD_NOT_ALLOWED"));
        mockMvc.perform(list("?authorKind=PARISH&authorCommunityId=" + communityOne.id().value()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].code").value("FIELD_NOT_ALLOWED"));
    }

    @Test
    void hidesNewsPublishedMoreThanOneYearAgoFromTheList() throws Exception {
        publish(new NewsAuthor.Parish(), "Expired", "Body", now.minus(Duration.ofDays(400)));
        publish(new NewsAuthor.Parish(), "Alive", "Body", now.minusSeconds(60));

        mockMvc.perform(list(""))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title").value("Alive"))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void anonymousVisitorsReadTheFullDetail() throws Exception {
        News published = publish(byCommunity(communityOne), "Notice", "Line one\nLine two", now.minusSeconds(60));

        mockMvc.perform(get("/api/news/" + published.id().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(published.id().value().toString()))
                .andExpect(jsonPath("$.title").value("Notice"))
                .andExpect(jsonPath("$.body").value("Line one\nLine two"))
                .andExpect(jsonPath("$.author.kind").value("COMMUNITY"))
                .andExpect(jsonPath("$.author.communityNumber").value(1))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.editedAt").doesNotExist())
                .andExpect(jsonPath("$.canManage").value(false));
    }

    @Test
    void theDetailReportsManagementToTheModeratorOfTheCommunity() throws Exception {
        News published = publish(byCommunity(communityOne), "Notice", "Body", now.minusSeconds(60));

        mockMvc.perform(get("/api/news/" + published.id().value())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(UserRole.MODERATOR, communityOne)))
                .andExpect(jsonPath("$.canManage").value(true));
        mockMvc.perform(get("/api/news/" + published.id().value())
                        .header(HttpHeaders.AUTHORIZATION, expiredBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canManage").value(false));
    }

    @Test
    void anUnknownNewsItemAnswersNotFound() throws Exception {
        mockMvc.perform(get("/api/news/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void anExpiredNewsItemAnswersNotFound() throws Exception {
        News expired = publish(new NewsAuthor.Parish(), "Expired", "Body", now.minus(Duration.ofDays(400)));

        mockMvc.perform(get("/api/news/" + expired.id().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
