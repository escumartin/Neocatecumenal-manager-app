package io.github.escumartin.neocatecumenal.community.domain;

import java.util.Optional;

public final class Marriage {

    private Marriage() {
    }

    public static void register(Actor actor, Community community, Member member, Optional<Member> candidate) {
        requireManagerOfActiveCommunity(actor, community);
        requireInCommunity(community, member);
        Member spouse = candidate.orElseThrow(Marriage::spouseNotInCommunity);
        if (spouse.id().equals(member.id())) {
            throw new CommunityFieldInvalid("spouseId", "SPOUSE_IS_SAME_MEMBER");
        }
        if (!spouse.communityId().equals(community.id())) {
            throw spouseNotInCommunity();
        }
        if (member.spouse().isPresent() || spouse.spouse().isPresent()) {
            throw new CommunityDomainException("MEMBER_ALREADY_MARRIED");
        }
        member.marryTo(spouse.id());
        spouse.marryTo(member.id());
    }

    public static void dissolve(Actor actor, Community community, Member member, Optional<Member> spouse) {
        requireManagerOfActiveCommunity(actor, community);
        requireInCommunity(community, member);
        MemberId spouseId = member.spouse().orElseThrow(() -> new CommunityDomainException("MEMBER_NOT_MARRIED"));
        Member other = spouse.filter(candidate -> candidate.id().equals(spouseId))
                .orElseThrow(StaleCounterpart::new);
        member.divorce();
        other.divorce();
    }

    private static void requireManagerOfActiveCommunity(Actor actor, Community community) {
        MemberAccessPolicy.requireCanManageMembers(actor, community.id());
        community.checkActive();
    }

    private static void requireInCommunity(Community community, Member member) {
        if (!member.communityId().equals(community.id())) {
            throw new MemberNotFound();
        }
    }

    private static CommunityFieldInvalid spouseNotInCommunity() {
        return new CommunityFieldInvalid("spouseId", "MEMBER_NOT_IN_COMMUNITY");
    }
}
