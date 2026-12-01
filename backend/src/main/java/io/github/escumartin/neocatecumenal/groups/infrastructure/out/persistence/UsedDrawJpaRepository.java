package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface UsedDrawJpaRepository extends JpaRepository<UsedDrawJpaEntity, UUID> {

    List<UsedDrawJpaEntity> findAllByCommunityIdOrderByMarkedAtAscIdAsc(UUID communityId);

    @Query("select distinct draw.communityId from UsedDrawRecord draw")
    Set<UUID> findCommunitiesWithHistory();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            insert into groups_used_draw (id, community_id, group_count, marked_at)
            values (:id, :communityId, :groupCount, :markedAt)
            on conflict (id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("communityId") UUID communityId,
            @Param("groupCount") short groupCount, @Param("markedAt") Instant markedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from groups_used_draw where id in (:ids)", nativeQuery = true)
    void deleteAllByIds(@Param("ids") Set<UUID> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            delete from groups_used_draw draw
            where draw.community_id = :communityId
            and (select count(*) from groups_used_draw_member member where member.used_draw_id = draw.id) < 2
            """, nativeQuery = true)
    int deleteUndersized(@Param("communityId") UUID communityId);

    @Query(value = "select pg_advisory_xact_lock(hashtextextended(cast(:communityId as text), 0)) is not null",
            nativeQuery = true)
    boolean lockCommunity(@Param("communityId") UUID communityId);
}
