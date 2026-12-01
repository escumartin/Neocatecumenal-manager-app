package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UsedDrawJpaAdapter implements UsedDrawRepository {

    private final UsedDrawJpaRepository draws;
    private final UsedDrawMemberJpaRepository members;

    @PersistenceContext
    private EntityManager entityManager;

    UsedDrawJpaAdapter(UsedDrawJpaRepository draws, UsedDrawMemberJpaRepository members) {
        this.draws = draws;
        this.members = members;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsedDraw> findByCommunity(UUID communityId) {
        List<UsedDrawJpaEntity> entities = draws.findAllByCommunityIdOrderByMarkedAtAscIdAsc(communityId);
        return toDomain(entities);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UsedDraw> findById(UUID id) {
        return draws.findById(id).flatMap(entity -> toDomain(List.of(entity)).stream().findFirst());
    }

    @Override
    @Transactional
    public boolean insertIfAbsent(UsedDraw draw) {
        int inserted = draws.insertIfAbsent(draw.id(), draw.communityId(), (short) draw.groupCount(),
                draw.markedAt());
        if (inserted == 0) {
            return false;
        }
        draw.groupOf().forEach((member, group) -> entityManager.persist(memberEntity(draw.id(), member, group)));
        entityManager.flush();
        return true;
    }

    @Override
    @Transactional
    public void deleteAll(Set<UUID> ids) {
        if (!ids.isEmpty()) {
            draws.deleteAllByIds(ids);
        }
    }

    @Override
    @Transactional
    public void removeMember(UUID memberId) {
        members.deleteByMember(memberId);
    }

    @Override
    @Transactional
    public int removeMembersNotIn(UUID communityId, Set<UUID> currentMembers) {
        return currentMembers.isEmpty() ? members.deleteAllOfCommunity(communityId)
                : members.deleteNotIn(communityId, currentMembers);
    }

    @Override
    @Transactional
    public int deleteUndersized(UUID communityId) {
        return draws.deleteUndersized(communityId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> communitiesWithHistory() {
        return draws.findCommunitiesWithHistory();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockCommunity(UUID communityId) {
        draws.lockCommunity(communityId);
    }

    private List<UsedDraw> toDomain(List<UsedDrawJpaEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        Map<UUID, Map<MemberRef, Integer>> groupsByDraw = new HashMap<>();
        members.findAllByKeyUsedDrawIdIn(entities.stream().map(entity -> entity.id).collect(Collectors.toSet()))
                .forEach(member -> groupsByDraw.computeIfAbsent(member.key.usedDrawId(), id -> new HashMap<>())
                        .put(new MemberRef(member.key.memberId()), (int) member.groupNumber));
        return entities.stream().filter(entity -> groupsByDraw.getOrDefault(entity.id, Map.of()).size() >= 2)
                .map(entity -> new UsedDraw(entity.id, entity.communityId, entity.groupCount, entity.markedAt,
                        groupsByDraw.get(entity.id))).toList();
    }

    private static UsedDrawMemberJpaEntity memberEntity(UUID drawId, MemberRef member, int group) {
        UsedDrawMemberJpaEntity entity = new UsedDrawMemberJpaEntity();
        entity.key = new UsedDrawMemberKey(drawId, member.value());
        entity.groupNumber = (short) group;
        return entity;
    }
}
