package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.application.port.in.ListNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsSummaryPage;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsPage;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import java.time.Clock;
import java.util.Optional;

public class ListNewsService implements ListNews {

    private final NewsRepository news;
    private final CommunityDirectory communities;
    private final Clock clock;

    public ListNewsService(NewsRepository news, CommunityDirectory communities, Clock clock) {
        this.news = news;
        this.communities = communities;
        this.clock = clock;
    }

    @Override
    public NewsSummaryPage list(Optional<Actor> actor, AuthorFilter filter, int page, int size) {
        NewsPage found = news.page(filter, RetentionCutoff.at(clock), page, size);
        var numbers = communities.numbers();
        var items = found.items().stream().map(item -> NewsViews.summary(item, actor, numbers)).toList();
        return new NewsSummaryPage(items, found.page(), found.size(), found.totalItems());
    }
}
