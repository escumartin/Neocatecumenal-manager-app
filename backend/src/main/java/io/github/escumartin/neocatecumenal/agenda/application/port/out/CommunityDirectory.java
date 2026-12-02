package io.github.escumartin.neocatecumenal.agenda.application.port.out;

import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import java.util.Optional;

public interface CommunityDirectory {

    boolean lockForShare(CommunityId id);

    Optional<CommunityInfo> find(CommunityId id);
}
