package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface UsedDrawMemberJpaRepository extends JpaRepository<UsedDrawMemberJpaEntity, UsedDrawMemberKey> {

    List<UsedDrawMemberJpaEntity> findAllByKeyUsedDrawIdIn(Collection<UUID> usedDrawIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from groups_used_draw_member where member_id = :memberId", nativeQuery = true)
    void deleteByMember(@Param("memberId") UUID memberId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            delete from groups_used_draw_member
            where used_draw_id in (select id from groups_used_draw where community_id = :communityId)
            """, nativeQuery = true)
    int deleteAllOfCommunity(@Param("communityId") UUID communityId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            delete from groups_used_draw_member
            where used_draw_id in (select id from groups_used_draw where community_id = :communityId)
            and member_id not in (:currentMembers)
            """, nativeQuery = true)
    int deleteNotIn(@Param("communityId") UUID communityId, @Param("currentMembers") Set<UUID> currentMembers);
}
