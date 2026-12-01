package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.SplitMode;
import java.util.Optional;
import java.util.UUID;

public interface GenerateRandomGroups {

    GeneratedDraw generate(Requester requester, Optional<UUID> communityId, GroupCount count, SplitMode mode);
}
