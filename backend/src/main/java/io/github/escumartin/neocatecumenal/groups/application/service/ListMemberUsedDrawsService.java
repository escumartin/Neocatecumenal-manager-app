package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.ListMemberUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.MemberUsedDrawView;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.Group;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupingPolicy;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.HistoryRetention;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class ListMemberUsedDrawsService implements ListMemberUsedDraws {

    private static final Logger log = LoggerFactory.getLogger(ListMemberUsedDrawsService.class);

    private final CommunityRosters rosters;
    private final UsedDrawRepository usedDraws;

    public ListMemberUsedDrawsService(CommunityRosters rosters, UsedDrawRepository usedDraws) {
        this.rosters = rosters;
        this.usedDraws = usedDraws;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberUsedDrawView> list(Requester requester, UUID memberId) {
        GroupingPolicy.requireManager(requester);
        UUID communityId = rosters.communityOfMember(memberId)
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        GroupingPolicy.authorizeManagedResource(requester, communityId);
        CommunityRosters.Roster roster = rosters.rosterOf(communityId)
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        GroupingPolicy.requireReadable(requester, roster.active());
        MemberRef subject = new MemberRef(memberId);
        List<UsedDraw> newestFirst = new ArrayList<>(usedDraws.findByCommunity(communityId));
        Collections.reverse(newestFirst);
        List<MemberUsedDrawView> views = newestFirst.stream().filter(draw -> draw.groupOf().containsKey(subject))
                .limit(HistoryRetention.MAX_RETAINED)
                .map(draw -> toView(draw, subject, roster.members())).flatMap(Optional::stream).toList();
        log.atInfo().addKeyValue("draws", views.size()).log("Repartos usados del hermano exportados");
        return views;
    }

    private static Optional<MemberUsedDrawView> toView(UsedDraw draw, MemberRef subject, List<GroupMember> roster) {
        return UsedDrawViews.of(draw, roster).groups().stream().filter(group -> contains(group, subject)).findFirst()
                .map(group -> new MemberUsedDrawView(draw.markedAt(), group.number(),
                        group.members().stream().filter(member -> !member.id().equals(subject)).toList()));
    }

    private static boolean contains(Group group, MemberRef subject) {
        return group.members().stream().anyMatch(member -> member.id().equals(subject));
    }
}
