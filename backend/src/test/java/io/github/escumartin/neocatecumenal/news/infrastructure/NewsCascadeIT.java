package io.github.escumartin.neocatecumenal.news.infrastructure;

import static io.github.escumartin.neocatecumenal.news.infrastructure.NewsWebFixture.asJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.escumartin.neocatecumenal.identity.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.Community;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteCommunityNews;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.News;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NewsCascadeIT {

    private static final long TIMEOUT_SECONDS = 30;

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

    @Autowired
    private TransactionTemplate transaction;

    @MockitoSpyBean
    private DeleteCommunityNews deleteCommunityNews;

    private NewsWebFixture fixture;
    private Community doomed;

    @BeforeEach
    void setUp() {
        fixture = new NewsWebFixture(users, communities, sessions, tokens, news, jdbc);
        jdbc.execute("truncate community_contact_consent, community_member, community cascade");
        fixture.reset();
        registerInCommunityModule(fixture.communityA, 1);
        doomed = communities.save(new Community(new io.github.escumartin.neocatecumenal.identity.domain.CommunityId(
                UUID.randomUUID()), new CommunityNumber(3)));
        registerInCommunityModule(doomed, 3);
    }

    private void registerInCommunityModule(Community community, int number) {
        jdbc.update("insert into community (id, number, status, version) values (?, ?, 'ACTIVE', 0)",
                community.id().value(), number);
    }

    private int newsCount() {
        return jdbc.queryForObject("select count(*) from news", Integer.class);
    }

    private int newsOf(UUID community) {
        return jdbc.queryForObject("select count(*) from news where author_community_id = ?", Integer.class,
                community);
    }

    private int communityRows(UUID community) {
        return jdbc.queryForObject("select count(*) from community where id = ?", Integer.class, community);
    }

    private Callable<MockHttpServletResponse> deleteDoomed() {
        return () -> mockMvc.perform(delete("/api/communities/" + doomed.id().value())
                .header(HttpHeaders.AUTHORIZATION, fixture.administrator)).andReturn().getResponse();
    }

    private Callable<MockHttpServletResponse> publishInDoomed() {
        String json = "{\"title\":\"Notice\",\"body\":\"Body\",\"authorKind\":\"COMMUNITY\",\"communityId\":\""
                + doomed.id().value() + "\"}";
        return () -> mockMvc.perform(asJson(post("/api/news"), fixture.administrator, json)).andReturn()
                .getResponse();
    }

    private List<MockHttpServletResponse> queuedBehindDoomedProjection(List<Callable<MockHttpServletResponse>> order)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(order.size());
        List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
        try {
            transaction.executeWithoutResult(status -> {
                jdbc.queryForList("select id from identity_community where id = ? for update", doomed.id().value());
                for (Callable<MockHttpServletResponse> action : order) {
                    futures.add(executor.submit(action));
                    awaitLockWaiters(futures.size());
                }
            });
            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                responses.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            executor.shutdownNow();
        }
    }

    private void awaitLockWaiters(int expected) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (System.nanoTime() < deadline) {
            jdbc.execute("select pg_stat_clear_snapshot()");
            Integer waiting = jdbc.queryForObject("select count(*) from pg_stat_activity where state = 'active' "
                    + "and wait_event_type = 'Lock' and datname = current_database() and pid <> pg_backend_pid()",
                    Integer.class);
            if (waiting != null && waiting >= expected) {
                return;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
        }
        throw new AssertionError("expected " + expected + " backends waiting for a lock");
    }

    @Test
    void deletingACommunityDeletesItsNewsAndNoOthers() throws Exception {
        fixture.communityNews(doomed);
        fixture.communityNews(doomed);
        News ofA = fixture.communityNews(fixture.communityA);
        News ofParish = fixture.parishNews();

        MockHttpServletResponse response = deleteDoomed().call();

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(newsOf(doomed.id().value())).isZero();
        assertThat(jdbc.queryForList("select id from news", UUID.class))
                .containsExactlyInAnyOrder(ofA.id().value(), ofParish.id().value());
    }

    @Test
    void deletingACommunityWithoutNewsLeavesTheRestUntouched() throws Exception {
        fixture.parishNews();

        MockHttpServletResponse response = deleteDoomed().call();

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(newsCount()).isEqualTo(1);
    }

    @Test
    void deletingAUserChangesNoNews() throws Exception {
        fixture.communityNews(fixture.communityA);
        fixture.parishNews();
        UUID registered = jdbc.queryForObject("select id from identity_user where role = 'REGISTERED'", UUID.class);

        int status = mockMvc.perform(delete("/api/users/" + registered).header(HttpHeaders.AUTHORIZATION,
                fixture.administrator)).andReturn().getResponse().getStatus();

        assertThat(status).isEqualTo(204);
        assertThat(newsCount()).isEqualTo(2);
    }

    @Test
    void aFailingNewsDeletionRollsBackTheCommunityDeletion() throws Exception {
        fixture.communityNews(doomed);
        doThrow(new IllegalStateException("news deletion failed")).when(deleteCommunityNews).deleteFor(any());

        int status = deleteDoomed().call().getStatus();

        assertThat(status).isGreaterThanOrEqualTo(500);
        assertThat(communityRows(doomed.id().value())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from identity_community where id = ?", Integer.class,
                doomed.id().value())).isEqualTo(1);
        assertThat(newsOf(doomed.id().value())).isEqualTo(1);
    }

    @Test
    void aPublicationQueuedBehindTheDeletionIsRejectedAndLeavesNoOrphan() throws Exception {
        List<MockHttpServletResponse> responses = queuedBehindDoomedProjection(
                List.of(deleteDoomed(), publishInDoomed()));

        assertThat(responses.get(0).getStatus()).isEqualTo(204);
        assertThat(responses.get(1).getStatus()).isEqualTo(422);
        assertThat(responses.get(1).getContentAsString()).contains("COMMUNITY_NOT_FOUND");
        assertThat(newsOf(doomed.id().value())).isZero();
    }

    @Test
    void aPublicationQueuedAheadOfTheDeletionIsDeletedWithTheCommunity() throws Exception {
        List<MockHttpServletResponse> responses = queuedBehindDoomedProjection(
                List.of(publishInDoomed(), deleteDoomed()));

        assertThat(responses.get(0).getStatus()).isEqualTo(201);
        assertThat(responses.get(1).getStatus()).isEqualTo(204);
        assertThat(newsOf(doomed.id().value())).isZero();
        assertThat(communityRows(doomed.id().value())).isZero();
    }
}
