package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.DeleteUsedDraw;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.GroupingPolicy;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class DeleteUsedDrawService implements DeleteUsedDraw {

    private static final Logger log = LoggerFactory.getLogger(DeleteUsedDrawService.class);

    private final CommunityRosters rosters;
    private final UsedDrawRepository usedDraws;
    private final DrawTickets tickets;
    private final Clock clock;
    private final GroupsMetrics metrics;
    private final UsedDrawHistory history;

    public DeleteUsedDrawService(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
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
    public void delete(Requester requester, UUID usedDrawId) {
        GroupingPolicy.requireManager(requester);
        UsedDraw draw = usedDraws.findById(usedDrawId).orElseThrow(() -> {
            metrics.drawDeleted(GroupsMetrics.DeleteOutcome.NOT_FOUND);
            return new GroupsDomainException("NOT_FOUND");
        });
        GroupingPolicy.authorizeManagedResource(requester, draw.communityId());
        usedDraws.lockCommunity(draw.communityId());
        CommunityRosters.Roster roster = rosters.rosterOf(draw.communityId())
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        GroupingPolicy.requireWritable(roster.active());
        usedDraws.deleteAll(Set.of(usedDrawId));
        tickets.revoke(usedDrawId, clock.instant());
        history.applyRetention(draw.communityId(), roster);
        metrics.drawDeleted(GroupsMetrics.DeleteOutcome.DELETED);
        log.atInfo().addKeyValue("communityId", draw.communityId()).addKeyValue("drawId", usedDrawId)
                .log("Reparto usado borrado");
    }
}
