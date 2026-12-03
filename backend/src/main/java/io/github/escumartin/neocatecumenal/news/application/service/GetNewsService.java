package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.GetNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import java.time.Clock;
import java.util.Optional;

public class GetNewsService implements GetNews {

    private final NewsRepository news;
    private final CommunityDirectory communities;
    private final Clock clock;

    public GetNewsService(NewsRepository news, CommunityDirectory communities, Clock clock) {
        this.news = news;
        this.communities = communities;
        this.clock = clock;
    }

    @Override
    public NewsView get(Optional<Actor> actor, NewsId id) {
        News found = news.find(id, RetentionCutoff.at(clock)).orElseThrow(NewsNotFound::new);
        return NewsViews.view(found, actor, communities.numbers());
    }
}
