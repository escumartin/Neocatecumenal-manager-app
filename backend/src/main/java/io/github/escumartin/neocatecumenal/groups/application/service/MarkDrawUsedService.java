package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.MarkDrawUsed;
import io.github.escumartin.neocatecumenal.groups.application.port.in.MarkResult;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupingPolicy;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class MarkDrawUsedService implements MarkDrawUsed {

    private static final Logger log = LoggerFactory.getLogger(MarkDrawUsedService.class);

    private final CommunityRosters rosters;
    private final UsedDrawRepository usedDraws;
    private final DrawTickets tickets;
    private final Clock clock;
    private final GroupsMetrics metrics;
    private final UsedDrawHistory history;

    public MarkDrawUsedService(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics) {
        this.rosters = rosters;
        this.usedDraws = usedDraws;
        this.tickets = tickets;
        this.clock = clock;
        this.metrics = metrics;
        this.history = new UsedDrawHistory(usedDraws, rosters, tickets, clock, metrics);
    }

    @Override
    @Transactional
    public MarkResult mark(Requester requester, String drawToken) {
        GroupingPolicy.requireManager(requester);
        if (drawToken == null || drawToken.isBlank()) {
            throw new GroupsFieldInvalid("drawToken", "REQUIRED");
        }
        PendingDraw pending = tickets.redeem(requester.userId(), drawToken, clock.instant())
                .orElseThrow(this::expired);
        UUID communityId = GroupingPolicy.resolveManagedCommunity(requester, Optional.of(pending.communityId()));
        usedDraws.lockCommunity(communityId);
        tickets.redeem(requester.userId(), drawToken, clock.instant()).orElseThrow(this::expired);
        CommunityRosters.Roster roster = rosters.rosterOf(communityId)
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        GroupingPolicy.requireWritable(roster.active());
        Optional<UsedDraw> stored = usedDraws.findById(pending.drawId())
                .filter(draw -> draw.communityId().equals(communityId));
        if (stored.isPresent()) {
            return existing(stored.get(), roster);
        }
        UsedDraw draw = new UsedDraw(pending.drawId(), communityId, pending.groupCount(),
                clock.instant().truncatedTo(ChronoUnit.MICROS), currentMembers(pending, roster));
        if (!usedDraws.insertIfAbsent(draw)) {
            return existing(usedDraws.findById(pending.drawId()).orElseThrow(this::expired), roster);
        }
        history.applyRetention(communityId, roster);
        metrics.drawMarked(GroupsMetrics.MarkOutcome.CREATED);
        log.atInfo().addKeyValue("communityId", communityId).addKeyValue("drawId", draw.id())
                .log("Reparto marcado como usado");
        return new MarkResult(UsedDrawViews.of(draw, roster.members()), true);
    }

    private MarkResult existing(UsedDraw draw, CommunityRosters.Roster roster) {
        metrics.drawMarked(GroupsMetrics.MarkOutcome.EXISTING);
        return new MarkResult(UsedDrawViews.of(draw, roster.members()), false);
    }

    private GroupsDomainException expired() {
        metrics.drawMarked(GroupsMetrics.MarkOutcome.EXPIRED);
        return new GroupsDomainException("DRAW_EXPIRED");
    }

    private Map<MemberRef, Integer> currentMembers(PendingDraw pending, CommunityRosters.Roster roster) {
        Set<MemberRef> current = roster.members().stream().map(GroupMember::id).collect(Collectors.toSet());
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        pending.groupOf().forEach((member, group) -> {
            if (current.contains(member)) {
                groupOf.put(member, group);
            }
        });
        if (groupOf.size() < 2) {
            throw expired();
        }
        return groupOf;
    }
}
