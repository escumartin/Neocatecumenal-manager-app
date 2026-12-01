package io.github.escumartin.neocatecumenal.community.application.service;

import io.github.escumartin.neocatecumenal.community.CommunityApi;
import io.github.escumartin.neocatecumenal.community.CommunityRoster;
import io.github.escumartin.neocatecumenal.community.RosterMember;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.CommunityId;
import io.github.escumartin.neocatecumenal.community.domain.CommunityStatus;
import io.github.escumartin.neocatecumenal.community.domain.DirectoryOrder;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class CommunityApiService implements CommunityApi {

    private final CommunityRepository communities;
    private final MemberRepository members;

    public CommunityApiService(CommunityRepository communities, MemberRepository members) {
        this.communities = communities;
        this.members = members;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CommunityRoster> roster(UUID communityId) {
        CommunityId id = new CommunityId(communityId);
        return communities.findById(id).map(community -> new CommunityRoster(
                community.status() == CommunityStatus.ACTIVE,
                DirectoryOrder.sorted(members.findByCommunity(id)).stream()
                        .map(member -> new RosterMember(member.id().value(), member.name().givenName(),
                                member.name().surnames(), member.spouse().map(MemberId::value)))
                        .toList()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> communityOfMember(UUID memberId) {
        return members.findById(new MemberId(memberId)).map(member -> member.communityId().value());
    }
}
