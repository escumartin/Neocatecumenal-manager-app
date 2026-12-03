package io.github.escumartin.neocatecumenal.news.application;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsPage;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class InMemoryNewsRepository implements NewsRepository {

    private final Map<NewsId, News> stored = new LinkedHashMap<>();
    private final List<String> trace;

    InMemoryNewsRepository() {
        this(new ArrayList<>());
    }

    InMemoryNewsRepository(List<String> trace) {
        this.trace = trace;
    }

    List<News> all() {
        return List.copyOf(stored.values());
    }

    @Override
    public News save(News news) {
        trace.add("save");
        stored.put(news.id(), news);
        return news;
    }

    @Override
    public Optional<News> find(NewsId id, Instant cutoff) {
        return Optional.ofNullable(stored.get(id)).filter(news -> !news.isExpired(cutoff));
    }

    @Override
    public NewsPage page(AuthorFilter filter, Instant cutoff, int page, int size) {
        List<News> matching = stored.values().stream()
                .filter(news -> !news.isExpired(cutoff))
                .filter(news -> matches(filter, news.author()))
                .sorted(Comparator.comparing(News::publishedAt).reversed())
                .toList();
        List<News> items = matching.stream().skip((long) page * size).limit(size).toList();
        return new NewsPage(items, page, size, matching.size());
    }

    @Override
    public void delete(NewsId id) {
        stored.remove(id);
    }

    @Override
    public int deleteByCommunity(CommunityId community) {
        return removeIf(news -> news.author() instanceof NewsAuthor.CommunityAuthor author
                && author.community().equals(community));
    }

    @Override
    public int deletePublishedBefore(Instant cutoff) {
        return removeIf(news -> news.isExpired(cutoff));
    }

    private int removeIf(java.util.function.Predicate<News> condition) {
        int before = stored.size();
        stored.values().removeIf(condition);
        return before - stored.size();
    }

    private static boolean matches(AuthorFilter filter, NewsAuthor author) {
        return switch (filter) {
            case AuthorFilter.Any any -> true;
            case AuthorFilter.ParishOnly parish -> author instanceof NewsAuthor.Parish;
            case AuthorFilter.OfCommunity of -> author instanceof NewsAuthor.CommunityAuthor community
                    && community.community().equals(of.community());
        };
    }
}
