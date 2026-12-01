package io.github.escumartin.neocatecumenal.groups.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws.PurgeReport;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

class UsedDrawPurgeJobTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private Logger rootLogger;

    @BeforeEach
    void attachAppender() {
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        rootLogger.detachAppender(appender);
        appender.stop();
    }

    private UsedDrawPurgeJob job(PurgeUsedDraws purge) {
        return new UsedDrawPurgeJob(purge, registry, clock);
    }

    private double runs(String result) {
        return registry.get("groups.purge.runs").tag("result", result).counter().count();
    }

    @Test
    void aScheduledRunInvokesThePurgeOnce() {
        int[] runs = {0};

        job(() -> {
            runs[0]++;
            return new PurgeReport(1, 0, 0);
        }).purge();

        assertThat(runs[0]).isEqualTo(1);
    }

    @Test
    void aSuccessfulRunIsCountedTimedAndMarksTheLastSuccess() {
        job(() -> new PurgeReport(2, 3, 0)).purge();

        assertThat(runs("ok")).isEqualTo(1);
        assertThat(registry.get("groups.purge.duration").timer().count()).isEqualTo(1);
        assertThat(registry.get("groups.purge.last.success").gauge().value()).isEqualTo(NOW.getEpochSecond());
    }

    @Test
    void theLastSuccessIsZeroUntilARunSucceeds() {
        job(() -> new PurgeReport(0, 0, 0));

        assertThat(registry.get("groups.purge.last.success").gauge().value()).isZero();
    }

    @Test
    void aFailingPurgeDoesNotEscapeTheScheduledRunAndIsLoggedWithItsCause() {
        PurgeUsedDraws failing = () -> {
            throw new IllegalStateException("database unavailable");
        };

        assertThatCode(() -> job(failing).purge()).doesNotThrowAnyException();

        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage()).isEqualTo("Fallo al conciliar el historial de repartos");
            assertThat(event.getThrowableProxy().getMessage()).isEqualTo("database unavailable");
        });
        assertThat(runs("error")).isEqualTo(1);
        assertThat(registry.get("groups.purge.last.success").gauge().value()).isZero();
        assertThat(registry.get("groups.purge.duration").timer().count()).isEqualTo(1);
    }

    @Test
    void aRunWithFailedCommunitiesCountsAsAnErrorAndKeepsTheLastSuccess() {
        job(() -> new PurgeReport(2, 1, 1)).purge();

        assertThat(runs("error")).isEqualTo(1);
        assertThat(registry.get("groups.purge.last.success").gauge().value()).isZero();
    }

    @Test
    void theRunCountersExistFromTheStartWithBothResults() {
        job(() -> new PurgeReport(0, 0, 0));

        assertThat(runs("ok")).isZero();
        assertThat(runs("error")).isZero();
    }

    @Test
    void theJobRunsEveryHour() throws NoSuchMethodException {
        Method method = UsedDrawPurgeJob.class.getDeclaredMethod("purge");

        assertThat(method.getAnnotation(Scheduled.class).fixedDelayString()).isEqualTo("PT1H");
    }
}
