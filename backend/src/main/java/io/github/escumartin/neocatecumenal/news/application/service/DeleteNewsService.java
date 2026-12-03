package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteNews;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsPolicy;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class DeleteNewsService implements DeleteNews {

    private static final Logger log = LoggerFactory.getLogger(DeleteNewsService.class);

    private final NewsRepository news;
    private final Clock clock;

    public DeleteNewsService(NewsRepository news, Clock clock) {
        this.news = news;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void delete(Actor actor, NewsId id) {
        News found = news.find(id, RetentionCutoff.at(clock)).orElseThrow(NewsNotFound::new);
        NewsPolicy.requireCanManage(actor, found);
        news.delete(id);
        AuthorCommunityIds.describe(log.atInfo().addKeyValue("newsId", id.value()), found.author())
                .log("Noticia borrada");
    }
}
