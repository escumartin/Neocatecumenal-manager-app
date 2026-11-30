package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.GroupingPolicy;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

public class GenerateRandomGroupsService implements GenerateRandomGroups {

    private final CommunityRosters rosters;
    private final RandomGenerator random;

    public GenerateRandomGroupsService(CommunityRosters rosters, RandomGenerator random) {
        this.rosters = rosters;
        this.random = random;
    }

    @Override
    public Draw generate(Requester requester, Optional<UUID> communityId, GroupCount count) {
        UUID target = GroupingPolicy.resolveCommunity(requester, communityId);
        CommunityRosters.Roster roster = rosters.rosterOf(target)
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        if (!roster.active()) {
            throw new GroupsDomainException("COMMUNITY_DEACTIVATED");
        }
        return Draw.of(roster.members(), count, random);
    }
}
