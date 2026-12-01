package io.github.escumartin.neocatecumenal.community.application.service;

import io.github.escumartin.neocatecumenal.community.MemberTransferred;
import io.github.escumartin.neocatecumenal.community.application.port.in.MemberView;
import io.github.escumartin.neocatecumenal.community.application.port.in.TransferMember;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityEvents;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.UserDirectory;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.Community;
import io.github.escumartin.neocatecumenal.community.domain.CommunityId;
import io.github.escumartin.neocatecumenal.community.domain.CommunityNotFound;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberAccessPolicy;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.MemberNotFound;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class TransferMemberService implements TransferMember {

    private static final Logger log = LoggerFactory.getLogger(TransferMemberService.class);

    private final CommunityRepository communities;
    private final MemberRepository members;
    private final UserDirectory users;
    private final CommunityEvents events;

    public TransferMemberService(CommunityRepository communities, MemberRepository members, UserDirectory users,
            CommunityEvents events) {
        this.communities = communities;
        this.members = members;
        this.users = users;
        this.events = events;
    }

    @Override
    @Transactional
    public MemberView transfer(Actor actor, MemberId id, CommunityId targetId) {
        MemberAccessPolicy.requireCanTransfer(actor);
        Member read = members.findById(id).orElseThrow(MemberNotFound::new);
        CommunityId originId = read.communityId();
        List<Community> locked = communities.lockInIdOrder(originId, targetId);
        Community origin = find(locked, originId);
        Community target = find(locked, targetId);
        MemberLocks.Locked lockedCouple = MemberLocks.lockInIdOrder(members, read, read.spouse());
        Member member = lockedCouple.member();
        member.transferTo(origin, target);
        if (!originId.equals(targetId)) {
            lockedCouple.counterpart().ifPresent(spouse -> {
                spouse.divorce();
                members.save(spouse);
            });
            members.save(member);
            member.linkedUserId().ifPresent(userId -> users.moveUser(userId, targetId));
            events.publish(new MemberTransferred(id.value(), originId.value(), targetId.value()));
            log.atInfo().addKeyValue("actorId", actor.id().value()).addKeyValue("memberId", id.value())
                    .addKeyValue("fromCommunityId", originId.value()).addKeyValue("toCommunityId", targetId.value())
                    .log("Hermano trasladado de comunidad");
        }
        return new MemberView(member, MemberLocks.isResponsible(communities, member));
    }

    private static Community find(List<Community> locked, CommunityId id) {
        return locked.stream().filter(community -> community.id().equals(id)).findFirst()
                .orElseThrow(CommunityNotFound::new);
    }
}
