package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ListUsedDraws {

    List<UsedDrawView> list(Requester requester, Optional<UUID> communityId);
}
