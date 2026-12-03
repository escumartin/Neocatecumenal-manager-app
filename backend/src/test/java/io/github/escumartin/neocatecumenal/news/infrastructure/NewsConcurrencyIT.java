package io.github.escumartin.neocatecumenal.news.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class NewsConcurrencyIT {

    private static final Actor ADMINISTRATOR = new Actor(ActorRole.ADMINISTRATOR,
            new CommunityId(UUID.randomUUID()));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private EditNews editNews;

    @Autowired
    private DeleteNews deleteNews;

    @Autowired
    private NewsRepository news;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private JdbcTemplate jdbc;

    private NewsId id;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate news cascade");
        id = news.save(News.publish(new NewsId(UUID.randomUUID()), new NewsAuthor.Parish(), new NewsTitle("Original"),
                new NewsBody("Body"), Instant.now().minusSeconds(60))).id();
    }

    @Test
    void twoSimultaneousEditionsWithTheSameVersionApplyOneAndRejectTheOther() throws Exception {
        CountDownLatch slowHasRead = new CountDownLatch(1);
        CountDownLatch fastHasCommitted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<RuntimeException> slow = () -> {
                try {
                    new TransactionTemplate(transactions).executeWithoutResult(status -> {
                        news.find(id, Instant.EPOCH);
                        slowHasRead.countDown();
                        await(fastHasCommitted);
                        editNews.edit(ADMINISTRATOR, new EditNewsCommand(id, 0, "Slow", "Body"));
                    });
                    return null;
                } catch (RuntimeException failure) {
                    return failure;
                }
            };
            Future<RuntimeException> slowOutcome = executor.submit(slow);
            await(slowHasRead);
            editNews.edit(ADMINISTRATOR, new EditNewsCommand(id, 0, "Fast", "Body"));
            fastHasCommitted.countDown();

            RuntimeException rejected = slowOutcome.get(30, TimeUnit.SECONDS);

            assertThat(rejected).isInstanceOfAny(ConcurrentModification.class, OptimisticLockingFailureException.class);
            assertThat(jdbc.queryForObject("select title from news", String.class)).isEqualTo("Fast");
            assertThat(jdbc.queryForObject("select version from news", Long.class)).isEqualTo(1L);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void editingADeletedNewsItemIsNotFound() {
        deleteNews.delete(ADMINISTRATOR, id);

        assertThatThrownBy(() -> editNews.edit(ADMINISTRATOR, new EditNewsCommand(id, 0, "Late", "Body")))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void deletingADeletedNewsItemIsNotFound() {
        deleteNews.delete(ADMINISTRATOR, id);

        assertThatThrownBy(() -> deleteNews.delete(ADMINISTRATOR, id)).isInstanceOf(NewsNotFound.class);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Latch timed out");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }
}
