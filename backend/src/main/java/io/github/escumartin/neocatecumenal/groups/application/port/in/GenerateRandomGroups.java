package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import java.util.Optional;
import java.util.UUID;

public interface GenerateRandomGroups {

    Draw generate(Requester requester, Optional<UUID> communityId, GroupCount count);
}
