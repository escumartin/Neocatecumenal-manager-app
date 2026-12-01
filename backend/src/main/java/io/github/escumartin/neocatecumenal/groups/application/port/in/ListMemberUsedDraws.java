package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import java.util.List;
import java.util.UUID;

public interface ListMemberUsedDraws {

    List<MemberUsedDrawView> list(Requester requester, UUID memberId);
}
