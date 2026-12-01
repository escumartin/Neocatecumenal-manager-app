package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import java.util.UUID;

public interface DeleteUsedDraw {

    void delete(Requester requester, UUID usedDrawId);
}
