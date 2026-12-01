package io.github.escumartin.neocatecumenal.groups.application.port.in;

import java.util.UUID;

public interface ForgetMember {

    void memberDeleted(UUID memberId, UUID communityId);

    void memberTransferred(UUID memberId, UUID fromCommunityId);
}
