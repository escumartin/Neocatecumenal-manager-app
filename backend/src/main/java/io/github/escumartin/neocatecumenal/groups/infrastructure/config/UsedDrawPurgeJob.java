package io.github.escumartin.neocatecumenal.groups.infrastructure.config;

import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws.PurgeReport;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
class UsedDrawPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(UsedDrawPurgeJob.class);

    private final PurgeUsedDraws purgeUsedDraws;
    private final Clock clock;
    private final Timer duration;
    private final Counter succeeded;
    private final Counter failed;
    private final AtomicLong lastSuccess = new AtomicLong();

    UsedDrawPurgeJob(PurgeUsedDraws purgeUsedDraws, MeterRegistry meters, Clock clock) {
        this.purgeUsedDraws = purgeUsedDraws;
        this.clock = clock;
        this.duration = meters.timer("groups.purge.duration");
        this.succeeded = meters.counter("groups.purge.runs", "result", "ok");
        this.failed = meters.counter("groups.purge.runs", "result", "error");
        Gauge.builder("groups.purge.last.success", lastSuccess, AtomicLong::doubleValue).register(meters);
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    void purge() {
        try {
            PurgeReport report = duration.recordCallable(purgeUsedDraws::purgeAll);
            if (report.failed() > 0) {
                failed.increment();
            } else {
                succeeded.increment();
                lastSuccess.set(clock.instant().getEpochSecond());
            }
        } catch (Exception e) {
            failed.increment();
            log.atError().setCause(e).log("Fallo al conciliar el historial de repartos");
        }
    }
}
