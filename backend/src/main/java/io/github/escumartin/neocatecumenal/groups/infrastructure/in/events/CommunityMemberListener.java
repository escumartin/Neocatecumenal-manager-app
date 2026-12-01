package io.github.escumartin.neocatecumenal.groups.infrastructure.in.events;

import io.github.escumartin.neocatecumenal.community.MemberDeleted;
import io.github.escumartin.neocatecumenal.community.MemberTransferred;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ForgetMember;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component("groupsCommunityMemberListener")
public class CommunityMemberListener {

    private final ForgetMember forgetMember;

    public CommunityMemberListener(ForgetMember forgetMember) {
        this.forgetMember = forgetMember;
    }

    @EventListener
    public void on(MemberDeleted event) {
        forgetMember.memberDeleted(event.memberId(), event.communityId());
    }

    @EventListener
    public void on(MemberTransferred event) {
        forgetMember.memberTransferred(event.memberId(), event.fromCommunityId());
    }
}
