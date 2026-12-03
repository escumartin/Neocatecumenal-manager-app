package io.github.escumartin.neocatecumenal.news.infrastructure.config;

import io.github.escumartin.neocatecumenal.news.application.port.in.PurgeExpiredNews;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class NewsPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(NewsPurgeJob.class);

    private final PurgeExpiredNews purge;

    NewsPurgeJob(PurgeExpiredNews purge) {
        this.purge = purge;
    }

    @Scheduled(cron = "0 50 3 * * *", zone = "Europe/Madrid")
    void purgeExpired() {
        try {
            purge.purge();
        } catch (RuntimeException e) {
            log.atError().setCause(e).log("Fallo al purgar noticias caducadas");
        }
    }
}
