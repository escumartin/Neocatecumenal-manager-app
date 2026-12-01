package io.github.escumartin.neocatecumenal.groups.application;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

class FakeCommunityRosters implements CommunityRosters {

    private final Map<UUID, Roster> rosters = new HashMap<>();
    final List<UUID> asked = new ArrayList<>();
    private final Set<UUID> failing = new HashSet<>();

    void failFor(UUID communityId) {
        failing.add(communityId);
    }

    void put(UUID communityId, Roster roster) {
        rosters.put(communityId, roster);
    }

    final Map<UUID, UUID> communityByMember = new HashMap<>();

    @Override
    public Optional<UUID> communityOfMember(UUID memberId) {
        return Optional.ofNullable(communityByMember.get(memberId));
    }

    @Override
    public Optional<Roster> rosterOf(UUID communityId) {
        asked.add(communityId);
        if (failing.contains(communityId)) {
            throw new IllegalStateException("roster unavailable");
        }
        return Optional.ofNullable(rosters.get(communityId));
    }
}
