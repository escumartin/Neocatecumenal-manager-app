package io.github.escumartin.neocatecumenal.groups.application;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class FakeCommunityRosters implements CommunityRosters {

    private final Map<UUID, Roster> rosters = new HashMap<>();
    final List<UUID> asked = new ArrayList<>();

    void put(UUID communityId, Roster roster) {
        rosters.put(communityId, roster);
    }

    @Override
    public Optional<Roster> rosterOf(UUID communityId) {
        asked.add(communityId);
        return Optional.ofNullable(rosters.get(communityId));
    }
}
