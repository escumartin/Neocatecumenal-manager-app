package io.github.escumartin.neocatecumenal.groups.infrastructure.out.community;

import io.github.escumartin.neocatecumenal.community.CommunityApi;
import io.github.escumartin.neocatecumenal.community.RosterMember;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CommunityRostersAdapter implements CommunityRosters {

    private final CommunityApi communities;

    public CommunityRostersAdapter(CommunityApi communities) {
        this.communities = communities;
    }

    @Override
    public Optional<Roster> rosterOf(UUID communityId) {
        return communities.roster(communityId).map(roster -> new Roster(roster.active(),
                roster.members().stream().map(CommunityRostersAdapter::toGroupMember).toList()));
    }

    @Override
    public Optional<UUID> communityOfMember(UUID memberId) {
        return communities.communityOfMember(memberId);
    }

    private static GroupMember toGroupMember(RosterMember member) {
        return new GroupMember(new MemberRef(member.id()), member.givenName(), member.surnames(),
                member.spouseId().map(MemberRef::new));
    }
}
