package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.ConvivenceCalendarLock;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import java.time.YearMonth;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class AdvisoryConvivenceCalendarLockIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private ConvivenceCalendarLock lock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void aSecondTransactionOnTheSameCommunityAndMonthWaitsForTheFirstToFinish() throws Exception {
        CommunityId community = new CommunityId(UUID.randomUUID());
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean secondAcquired = new AtomicBoolean();
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            lock.lock(community, YearMonth.of(2030, 5));
            holding.countDown();
            await(release);
        }));
        assertThat(holding.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            lock.lock(community, YearMonth.of(2030, 5));
            secondAcquired.set(true);
        }));

        try {
            second.get(1, TimeUnit.SECONDS);
        } catch (TimeoutException expected) {
            assertThat(secondAcquired).isFalse();
        }
        release.countDown();
        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);
        assertThat(secondAcquired).isTrue();
    }

    @Test
    void anotherMonthOrAnotherCommunityDoesNotWait() throws Exception {
        CommunityId community = new CommunityId(UUID.randomUUID());
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            lock.lock(community, YearMonth.of(2030, 5));
            holding.countDown();
            await(release);
        }));
        assertThat(holding.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Void> otherMonth = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(
                status -> lock.lock(community, YearMonth.of(2030, 6))));
        CompletableFuture<Void> otherCommunity = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(
                status -> lock.lock(new CommunityId(UUID.randomUUID()), YearMonth.of(2030, 5))));

        otherMonth.get(5, TimeUnit.SECONDS);
        otherCommunity.get(5, TimeUnit.SECONDS);
        release.countDown();
        first.get(10, TimeUnit.SECONDS);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
