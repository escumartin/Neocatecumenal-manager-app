package io.github.escumartin.neocatecumenal.community.application.port.out;

import io.github.escumartin.neocatecumenal.community.CommunityDeleted;
import io.github.escumartin.neocatecumenal.community.MemberDeleted;
import io.github.escumartin.neocatecumenal.community.MemberTransferred;

public interface CommunityEvents {

    void publish(MemberDeleted event);

    void publish(MemberTransferred event);

    void publish(CommunityDeleted event);
}
