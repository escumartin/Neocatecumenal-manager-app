package io.github.escumartin.neocatecumenal.community.application.service;

import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.Community;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberAccessPolicy;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.MemberNotFound;
import io.github.escumartin.neocatecumenal.identity.StaleLockOrderException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

final class MemberLocks {

    private MemberLocks() {
    }

    static Member visibleToManager(Actor actor, MemberRepository members, MemberId id) {
        MemberAccessPolicy.requireCanManageMembers(actor);
        Member member = members.findById(id).orElseThrow(MemberNotFound::new);
        if (!MemberAccessPolicy.canManageMembers(actor, member.communityId())) {
            throw new MemberNotFound();
        }
        return member;
    }

    static Member lockedForManagement(Actor actor, CommunityRepository communities, MemberRepository members,
            MemberId id) {
        Member read = visibleToManager(actor, members, id);
        Community community = CommunityLocks.lock(communities, read.communityId());
        MemberAccessPolicy.requireDirectoryAvailable(actor, community.status());
        Member locked = members.lock(id).orElseThrow(MemberNotFound::new);
        if (!locked.communityId().equals(read.communityId())) {
            throw new StaleLockOrderException();
        }
        return locked;
    }

    record LockedCouple(Community community, Member member, Optional<Member> counterpart) {
    }

    static LockedCouple lockedCouple(Actor actor, CommunityRepository communities, MemberRepository members,
            MemberId id, Function<Member, Optional<MemberId>> counterpartOf) {
        Member read = visibleToManager(actor, members, id);
        Community community = CommunityLocks.lock(communities, read.communityId());
        Optional<MemberId> counterpartId = counterpartOf.apply(read)
                .filter(candidate -> members.findById(candidate)
                        .filter(found -> found.communityId().equals(read.communityId())).isPresent());
        Locked locked = lockInIdOrder(members, read, counterpartId);
        return new LockedCouple(community, locked.member(), locked.counterpart());
    }

    record Locked(Member member, Optional<Member> counterpart) {
    }

    static Locked lockInIdOrder(MemberRepository members, Member read, Optional<MemberId> counterpartId) {
        Map<MemberId, Member> lockedById = new HashMap<>();
        Stream.concat(Stream.of(read.id()), counterpartId.stream())
                .distinct().sorted(Comparator.comparing(MemberId::value))
                .forEach(memberId -> members.lock(memberId).ifPresent(found -> lockedById.put(memberId, found)));
        Member member = Optional.ofNullable(lockedById.get(read.id())).orElseThrow(MemberNotFound::new);
        if (!member.communityId().equals(read.communityId()) || !member.spouse().equals(read.spouse())) {
            throw new StaleLockOrderException();
        }
        Optional<Member> counterpart = counterpartId
                .map(counterpartKey -> counterpartKey.equals(read.id()) ? member : lockedById.get(counterpartKey));
        return new Locked(member, counterpart);
    }

    static boolean isResponsible(CommunityRepository communities, Member member) {
        return communities.findById(member.communityId())
                .map(community -> community.responsibleMemberId().filter(member.id()::equals).isPresent())
                .orElse(false);
    }
}
