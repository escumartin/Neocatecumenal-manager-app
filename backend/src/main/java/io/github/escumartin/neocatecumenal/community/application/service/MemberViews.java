package io.github.escumartin.neocatecumenal.community.application.service;

import io.github.escumartin.neocatecumenal.community.application.port.in.MemberView;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberAccessPolicy;
import java.util.Optional;

final class MemberViews {

    private MemberViews() {
    }

    static MemberView of(Actor actor, MemberRepository members, Member member, boolean responsible) {
        Optional<Member> spouse = MemberAccessPolicy.canManageMembers(actor, member.communityId())
                ? member.spouse().flatMap(members::findById)
                : Optional.empty();
        return new MemberView(member, responsible, spouse);
    }
}
