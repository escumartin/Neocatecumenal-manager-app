package io.github.escumartin.neocatecumenal.news.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsPage;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class NewsPersistenceAdapter implements NewsRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "publishedAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));

    private final NewsSpringDataRepository repository;

    NewsPersistenceAdapter(NewsSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public News save(News news) {
        NewsEntity entity = copy(news, new NewsEntity());
        entity.version = news.version() == 0 ? null : news.version() - 1;
        try {
            return toDomain(repository.saveAndFlush(entity));
        } catch (OptimisticLockingFailureException failure) {
            throw new ConcurrentModification();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<News> find(NewsId id, Instant cutoff) {
        return repository.findById(id.value()).map(NewsPersistenceAdapter::toDomain)
                .filter(news -> !news.isExpired(cutoff));
    }

    @Override
    @Transactional(readOnly = true)
    public NewsPage page(AuthorFilter filter, Instant cutoff, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, NEWEST_FIRST);
        Page<NewsEntity> found = switch (filter) {
            case AuthorFilter.Any any -> repository.findByPublishedAtGreaterThanEqual(cutoff, pageable);
            case AuthorFilter.ParishOnly parish ->
                    repository.findByAuthorCommunityIdIsNullAndPublishedAtGreaterThanEqual(cutoff, pageable);
            case AuthorFilter.OfCommunity of ->
                    repository.findByAuthorCommunityIdAndPublishedAtGreaterThanEqual(of.community().value(), cutoff,
                            pageable);
        };
        return new NewsPage(found.getContent().stream().map(NewsPersistenceAdapter::toDomain).toList(), page, size,
                found.getTotalElements());
    }

    @Override
    @Transactional
    public void delete(NewsId id) {
        repository.deleteNewsById(id.value());
    }

    @Override
    @Transactional
    public int deleteByCommunity(CommunityId community) {
        return repository.deleteByAuthorCommunity(community.value());
    }

    @Override
    @Transactional
    public int deletePublishedBefore(Instant cutoff) {
        return repository.deletePublishedBefore(cutoff);
    }

    private static NewsEntity copy(News news, NewsEntity entity) {
        entity.id = news.id().value();
        entity.authorCommunityId = switch (news.author()) {
            case NewsAuthor.Parish parish -> null;
            case NewsAuthor.CommunityAuthor community -> community.community().value();
        };
        entity.title = news.title().value();
        entity.body = news.body().value();
        entity.publishedAt = news.publishedAt();
        entity.editedAt = news.editedAt().orElse(null);
        return entity;
    }

    private static News toDomain(NewsEntity entity) {
        NewsAuthor author = entity.authorCommunityId == null ? new NewsAuthor.Parish()
                : new NewsAuthor.CommunityAuthor(new CommunityId(entity.authorCommunityId));
        return News.restore(new NewsId(entity.id), author, new NewsTitle(entity.title), new NewsBody(entity.body),
                entity.publishedAt, Optional.ofNullable(entity.editedAt), entity.version);
    }
}
