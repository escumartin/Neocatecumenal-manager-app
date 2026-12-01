package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Requester;

public interface MarkDrawUsed {

    MarkResult mark(Requester requester, String drawToken);
}
