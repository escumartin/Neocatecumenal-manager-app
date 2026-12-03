package io.github.escumartin.neocatecumenal.news.infrastructure.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface NewsSpringDataRepository extends JpaRepository<NewsEntity, UUID> {

    Page<NewsEntity> findByPublishedAtGreaterThanEqual(Instant cutoff, Pageable pageable);

    Page<NewsEntity> findByAuthorCommunityIdIsNullAndPublishedAtGreaterThanEqual(Instant cutoff, Pageable pageable);

    Page<NewsEntity> findByAuthorCommunityIdAndPublishedAtGreaterThanEqual(UUID communityId, Instant cutoff,
            Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from news where id = :id", nativeQuery = true)
    int deleteNewsById(@Param("id") UUID id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from news where author_community_id = :communityId", nativeQuery = true)
    int deleteByAuthorCommunity(@Param("communityId") UUID communityId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from news where published_at < :cutoff", nativeQuery = true)
    int deletePublishedBefore(@Param("cutoff") Instant cutoff);
}
