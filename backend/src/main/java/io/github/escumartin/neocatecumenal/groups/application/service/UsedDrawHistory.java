package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.HistoryRetention;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

final class UsedDrawHistory {

    private final UsedDrawRepository usedDraws;
    private final CommunityRosters rosters;
    private final DrawTickets tickets;
    private final Clock clock;
    private final GroupsMetrics metrics;

    UsedDrawHistory(UsedDrawRepository usedDraws, CommunityRosters rosters, DrawTickets tickets, Clock clock,
            GroupsMetrics metrics) {
        this.usedDraws = usedDraws;
        this.rosters = rosters;
        this.tickets = tickets;
        this.clock = clock;
        this.metrics = metrics;
    }

    int reconcile(UUID communityId) {
        CommunityRosters.Roster roster = rosterOf(communityId);
        int memberRows = usedDraws.removeMembersNotIn(communityId, roster.members().stream()
                .map(member -> member.id().value()).collect(Collectors.toSet()));
        int undersized = usedDraws.deleteUndersized(communityId);
        metrics.historyPurged(undersized);
        return memberRows + undersized + applyRetention(communityId, roster);
    }

    int forgetMember(UUID memberId, UUID communityId) {
        usedDraws.removeMember(memberId);
        int undersized = usedDraws.deleteUndersized(communityId);
        metrics.historyPurged(undersized);
        return undersized + applyRetention(communityId, rosterOf(communityId));
    }

    int applyRetention(UUID communityId, CommunityRosters.Roster roster) {
        Set<UUID> purge = HistoryRetention.toPurge(usedDraws.findByCommunity(communityId), roster.members());
        usedDraws.deleteAll(purge);
        purge.forEach(drawId -> tickets.revoke(drawId, clock.instant()));
        metrics.historyPurged(purge.size());
        return purge.size();
    }

    private CommunityRosters.Roster rosterOf(UUID communityId) {
        return rosters.rosterOf(communityId).orElse(new CommunityRosters.Roster(false, List.of()));
    }
}
