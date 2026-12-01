package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.ListUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.UsedDrawView;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.GroupingPolicy;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.HistoryRetention;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ListUsedDrawsService implements ListUsedDraws {

    private final CommunityRosters rosters;
    private final UsedDrawRepository usedDraws;

    public ListUsedDrawsService(CommunityRosters rosters, UsedDrawRepository usedDraws) {
        this.rosters = rosters;
        this.usedDraws = usedDraws;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsedDrawView> list(Requester requester, Optional<UUID> communityId) {
        UUID target = GroupingPolicy.resolveManagedCommunity(requester, communityId);
        CommunityRosters.Roster roster = rosters.rosterOf(target)
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        List<UsedDraw> newestFirst = new ArrayList<>(usedDraws.findByCommunity(target));
        Collections.reverse(newestFirst);
        return newestFirst.stream().limit(HistoryRetention.MAX_RETAINED)
                .map(draw -> UsedDrawViews.of(draw, roster.members())).toList();
    }
}
