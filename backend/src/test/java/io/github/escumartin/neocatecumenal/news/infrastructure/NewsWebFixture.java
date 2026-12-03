package io.github.escumartin.neocatecumenal.news.infrastructure;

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
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

final class NewsWebFixture {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(900000);
    private static final AtomicInteger PUBLICATIONS = new AtomicInteger();
    private static final Instant BASE = Instant.now().minusSeconds(86400);

    private final UserRepository users;
    private final CommunityRepository communities;
    private final SessionRepository sessions;
    private final SessionTokenIssuer tokens;
    private final NewsRepository news;
    private final JdbcTemplate jdbc;

    Community communityA;
    Community communityB;
    String administrator;
    String moderatorA;
    String moderatorB;
    String registeredA;

    NewsWebFixture(UserRepository users, CommunityRepository communities, SessionRepository sessions,
            SessionTokenIssuer tokens, NewsRepository news, JdbcTemplate jdbc) {
        this.users = users;
        this.communities = communities;
        this.sessions = sessions;
        this.tokens = tokens;
        this.news = news;
        this.jdbc = jdbc;
    }

    void reset() {
        jdbc.execute("truncate news, identity_login_pair_throttle, identity_login_ip_throttle, identity_session, "
                + "identity_user, identity_community cascade");
        communityA = communities.save(new Community(new io.github.escumartin.neocatecumenal.identity.domain
                .CommunityId(UUID.randomUUID()), new CommunityNumber(1)));
        communityB = communities.save(new Community(new io.github.escumartin.neocatecumenal.identity.domain
                .CommunityId(UUID.randomUUID()), new CommunityNumber(2)));
        administrator = bearerFor(UserRole.ADMINISTRATOR, communityA);
        moderatorA = bearerFor(UserRole.MODERATOR, communityA);
        moderatorB = bearerFor(UserRole.MODERATOR, communityB);
        registeredA = bearerFor(UserRole.REGISTERED, communityA);
    }

    String bearerFor(UserRole role, Community community) {
        return bearerFor(role, community, false);
    }

    String bearerFor(UserRole role, Community community, boolean pendingSteps) {
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), role, community.id(),
                new PasswordHash("{argon2}hash"), pendingSteps,
                pendingSteps ? null : new PrivacyConsent("v1", Instant.now())));
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(user.id(), issued.hash(), Instant.now()));
        return "Bearer " + issued.token();
    }

    CommunityId newsCommunity(Community community) {
        return new CommunityId(community.id().value());
    }

    News parishNews() {
        return stored(new NewsAuthor.Parish());
    }

    News communityNews(Community community) {
        return stored(new NewsAuthor.CommunityAuthor(newsCommunity(community)));
    }

    private News stored(NewsAuthor author) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Title"),
                new NewsBody("Body"), BASE.plusSeconds(PUBLICATIONS.incrementAndGet())));
    }

    static MockHttpServletRequestBuilder asJson(MockHttpServletRequestBuilder builder, String bearer, String body) {
        return builder.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}
