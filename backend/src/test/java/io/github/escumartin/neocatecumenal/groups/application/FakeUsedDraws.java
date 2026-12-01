package io.github.escumartin.neocatecumenal.groups.application;

import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

class FakeUsedDraws implements UsedDrawRepository {

    final Map<UUID, UsedDraw> stored = new HashMap<>();
    final List<String> calls = new ArrayList<>();
    UsedDraw insertedByAnotherTransaction;
    Runnable onLock = () -> {
    };

    void add(UsedDraw draw) {
        stored.put(draw.id(), draw);
    }

    List<UsedDraw> all() {
        return stored.values().stream().sorted(Comparator.comparing(UsedDraw::markedAt).thenComparing(UsedDraw::id))
                .toList();
    }

    @Override
    public List<UsedDraw> findByCommunity(UUID communityId) {
        calls.add("findByCommunity");
        return all().stream().filter(draw -> draw.communityId().equals(communityId)).toList();
    }

    @Override
    public Optional<UsedDraw> findById(UUID id) {
        calls.add("findById");
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public boolean insertIfAbsent(UsedDraw draw) {
        calls.add("insertIfAbsent");
        if (insertedByAnotherTransaction != null) {
            stored.put(insertedByAnotherTransaction.id(), insertedByAnotherTransaction);
            insertedByAnotherTransaction = null;
        }
        return stored.putIfAbsent(draw.id(), draw) == null;
    }

    @Override
    public void deleteAll(Set<UUID> ids) {
        calls.add("deleteAll");
        ids.forEach(stored::remove);
    }

    @Override
    public void removeMember(UUID memberId) {
        calls.add("removeMember");
        keepOnly(draw -> new HashSet<>(draw.groupOf().keySet()).stream()
                .filter(member -> !member.value().equals(memberId)).collect(Collectors.toSet()));
    }

    @Override
    public int removeMembersNotIn(UUID communityId, Set<UUID> currentMembers) {
        calls.add("removeMembersNotIn");
        return keepOnly(draw -> draw.communityId().equals(communityId)
                ? draw.groupOf().keySet().stream().filter(member -> currentMembers.contains(member.value()))
                        .collect(Collectors.toSet())
                : draw.groupOf().keySet());
    }

    @Override
    public int deleteUndersized(UUID communityId) {
        calls.add("deleteUndersized");
        return 0;
    }

    @Override
    public Set<UUID> communitiesWithHistory() {
        calls.add("communitiesWithHistory");
        Set<UUID> communities = new HashSet<>();
        stored.values().forEach(draw -> communities.add(draw.communityId()));
        return communities;
    }

    @Override
    public void lockCommunity(UUID communityId) {
        calls.add("lockCommunity:" + communityId);
        onLock.run();
    }

    private int keepOnly(Function<UsedDraw, Collection<MemberRef>> membersToKeep) {
        int removedRows = 0;
        for (UsedDraw draw : new ArrayList<>(stored.values())) {
            Set<MemberRef> keep = new HashSet<>(membersToKeep.apply(draw));
            Map<MemberRef, Integer> groupOf = new HashMap<>();
            draw.groupOf().forEach((member, group) -> {
                if (keep.contains(member)) {
                    groupOf.put(member, group);
                }
            });
            removedRows += draw.groupOf().size() - groupOf.size();
            if (groupOf.size() < 2) {
                stored.remove(draw.id());
            } else {
                stored.put(draw.id(), new UsedDraw(draw.id(), draw.communityId(), draw.groupCount(), draw.markedAt(),
                        groupOf));
            }
        }
        return removedRows;
    }
}
