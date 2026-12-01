package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.transaction.support.TransactionOperations;

public class PurgeUsedDrawsService implements PurgeUsedDraws {

    private static final Logger log = LoggerFactory.getLogger(PurgeUsedDrawsService.class);

    private final UsedDrawRepository usedDraws;
    private final UsedDrawHistory history;
    private final TransactionOperations transactions;

    public PurgeUsedDrawsService(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics, TransactionOperations transactions) {
        this.usedDraws = usedDraws;
        this.history = new UsedDrawHistory(usedDraws, rosters, tickets, clock, metrics);
        this.transactions = transactions;
    }

    @Override
    public PurgeReport purgeAll() {
        int communities = 0;
        int rows = 0;
        int failed = 0;
        for (UUID communityId : usedDraws.communitiesWithHistory()) {
            communities++;
            try {
                Integer removed = transactions.execute(status -> reconcile(communityId));
                rows += removed == null ? 0 : removed;
            } catch (RuntimeException e) {
                failed++;
                log.atError().setCause(e).addKeyValue("communityId", communityId)
                        .log("Fallo al conciliar el historial de repartos de una comunidad");
            }
        }
        log.atLevel(rows == 0 && failed == 0 ? Level.DEBUG : Level.INFO).addKeyValue("communities", communities)
                .addKeyValue("rows", rows).addKeyValue("failed", failed).log("Historial de repartos conciliado");
        return new PurgeReport(communities, rows, failed);
    }

    private int reconcile(UUID communityId) {
        usedDraws.lockCommunity(communityId);
        return history.reconcile(communityId);
    }
}
