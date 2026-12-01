package io.github.escumartin.neocatecumenal.community.application.service;

import io.github.escumartin.neocatecumenal.community.application.port.in.MemberView;
import io.github.escumartin.neocatecumenal.community.application.port.in.RegisterMarriage;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.Marriage;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class RegisterMarriageService implements RegisterMarriage {

    private static final Logger log = LoggerFactory.getLogger(RegisterMarriageService.class);

    private final CommunityRepository communities;
    private final MemberRepository members;

    public RegisterMarriageService(CommunityRepository communities, MemberRepository members) {
        this.communities = communities;
        this.members = members;
    }

    @Override
    @Transactional
    public MemberView register(Actor actor, MemberId id, MemberId spouseId) {
        MemberLocks.LockedCouple couple = MemberLocks.lockedCouple(actor, communities, members, id,
                read -> Optional.of(spouseId));
        Member member = couple.member();
        Marriage.register(actor, couple.community(), member, couple.counterpart());
        Member spouse = couple.counterpart().orElseThrow();
        members.clearSpouseReferencesTo(member.id());
        members.clearSpouseReferencesTo(spouse.id());
        members.save(member);
        members.save(spouse);
        log.atInfo().addKeyValue("actorId", actor.id().value()).log("Matrimonio registrado");
        return new MemberView(member, MemberLocks.isResponsible(communities, member), Optional.of(spouse));
    }
}
