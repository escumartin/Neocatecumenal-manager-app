package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.EditNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsPolicy;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class EditNewsService implements EditNews {

    private static final Logger log = LoggerFactory.getLogger(EditNewsService.class);

    private final NewsRepository news;
    private final CommunityDirectory communities;
    private final Clock clock;

    public EditNewsService(NewsRepository news, CommunityDirectory communities, Clock clock) {
        this.news = news;
        this.communities = communities;
        this.clock = clock;
    }

    @Override
    @Transactional
    public NewsView edit(Actor actor, EditNewsCommand command) {
        News found = news.find(command.id(), RetentionCutoff.at(clock)).orElseThrow(NewsNotFound::new);
        NewsPolicy.requireCanManage(actor, found);
        NewsTitle title = new NewsTitle(command.title());
        NewsBody body = new NewsBody(command.body());
        boolean changed = found.edit(command.expectedVersion(), title, body, clock.instant());
        News saved = changed ? news.save(found) : found;
        AuthorCommunityIds.describe(log.atInfo().addKeyValue("newsId", saved.id().value()), saved.author())
                .log("Noticia editada");
        return NewsViews.view(saved, Optional.of(actor), communities.numbers());
    }
}
