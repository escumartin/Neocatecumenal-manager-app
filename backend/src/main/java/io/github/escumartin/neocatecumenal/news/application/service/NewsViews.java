package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsSummaryView;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsPolicy;
import java.util.Map;
import java.util.Optional;

final class NewsViews {

    private NewsViews() {
    }

    static AuthorLabel labelOf(NewsAuthor author, Map<CommunityId, Integer> numbers) {
        return switch (author) {
            case NewsAuthor.Parish parish -> new AuthorLabel.Parish();
            case NewsAuthor.CommunityAuthor community -> new AuthorLabel.CommunityNumber(
                    community.community(), numberOf(community.community(), numbers));
        };
    }

    private static int numberOf(CommunityId community, Map<CommunityId, Integer> numbers) {
        Integer number = numbers.get(community);
        if (number == null) {
            throw new IllegalStateException("Community of a news item is missing");
        }
        return number;
    }

    static NewsView view(News news, Optional<Actor> actor, Map<CommunityId, Integer> numbers) {
        return new NewsView(news.id(), labelOf(news.author(), numbers), news.title().value(), news.body().value(),
                news.publishedAt(), news.editedAt(), news.version(), NewsPolicy.canManage(actor, news));
    }

    static NewsSummaryView summary(News news, Optional<Actor> actor, Map<CommunityId, Integer> numbers) {
        return new NewsSummaryView(news.id(), labelOf(news.author(), numbers), news.title().value(),
                Excerpt.of(news.body().value()), news.publishedAt(), news.editedAt(),
                NewsPolicy.canManage(actor, news));
    }
}
