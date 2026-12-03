package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.PurgeExpiredNews;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class PurgeExpiredNewsService implements PurgeExpiredNews {

    private static final Logger log = LoggerFactory.getLogger(PurgeExpiredNewsService.class);

    private final NewsRepository news;
    private final Clock clock;

    public PurgeExpiredNewsService(NewsRepository news, Clock clock) {
        this.news = news;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void purge() {
        int deleted = news.deletePublishedBefore(RetentionCutoff.at(clock));
        if (deleted > 0) {
            log.atInfo().addKeyValue("deletedCount", deleted).log("Noticias caducadas eliminadas");
        }
    }
}
