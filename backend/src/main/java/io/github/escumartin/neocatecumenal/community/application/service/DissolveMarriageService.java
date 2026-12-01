package io.github.escumartin.neocatecumenal.community.application.service;

import io.github.escumartin.neocatecumenal.community.application.port.in.DissolveMarriage;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.Marriage;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.StaleCounterpart;
import io.github.escumartin.neocatecumenal.identity.StaleLockOrderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class DissolveMarriageService implements DissolveMarriage {

    private static final Logger log = LoggerFactory.getLogger(DissolveMarriageService.class);

    private final CommunityRepository communities;
    private final MemberRepository members;

    public DissolveMarriageService(CommunityRepository communities, MemberRepository members) {
        this.communities = communities;
        this.members = members;
    }

    @Override
    @Transactional
    public void dissolve(Actor actor, MemberId id) {
        MemberLocks.LockedCouple couple = MemberLocks.lockedCouple(actor, communities, members, id,
                Member::spouse);
        Member member = couple.member();
        try {
            Marriage.dissolve(actor, couple.community(), member, couple.counterpart());
        } catch (StaleCounterpart stale) {
            throw new StaleLockOrderException();
        }
        Member spouse = couple.counterpart().orElseThrow();
        members.clearSpouseReferencesTo(member.id());
        members.clearSpouseReferencesTo(spouse.id());
        members.save(member);
        members.save(spouse);
        log.atInfo().addKeyValue("actorId", actor.id().value()).log("Matrimonio deshecho");
    }
}
