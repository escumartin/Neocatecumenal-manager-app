package io.github.escumartin.neocatecumenal.news.application.port.out;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.time.Instant;
import java.util.Optional;

public interface NewsRepository {

    News save(News news);

    Optional<News> find(NewsId id, Instant cutoff);

    NewsPage page(AuthorFilter filter, Instant cutoff, int page, int size);

    void delete(NewsId id);

    int deleteByCommunity(CommunityId community);

    int deletePublishedBefore(Instant cutoff);
}
