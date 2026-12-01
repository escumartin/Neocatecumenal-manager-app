package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.ForgetMember;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class ForgetMemberService implements ForgetMember {

    private static final Logger log = LoggerFactory.getLogger(ForgetMemberService.class);

    private final UsedDrawRepository usedDraws;
    private final UsedDrawHistory history;

    public ForgetMemberService(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics) {
        this.usedDraws = usedDraws;
        this.history = new UsedDrawHistory(usedDraws, rosters, tickets, clock, metrics);
    }

    @Override
    @Transactional
    public void memberDeleted(UUID memberId, UUID communityId) {
        usedDraws.lockCommunity(communityId);
        int removed = history.forgetMember(memberId, communityId);
        log.atInfo().addKeyValue("communityId", communityId).addKeyValue("draws", removed)
                .log("Hermano borrado quitado del historial de repartos");
    }

    @Override
    @Transactional
    public void memberTransferred(UUID memberId, UUID fromCommunityId) {
        usedDraws.lockCommunity(fromCommunityId);
        int removed = history.reconcile(fromCommunityId);
        log.atInfo().addKeyValue("communityId", fromCommunityId).addKeyValue("rows", removed)
                .log("Hermano trasladado quitado del historial de repartos de su comunidad de origen");
    }
}
