package io.github.escumartin.neocatecumenal.community.application.port.in;

import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;

public interface DissolveMarriage {

    void dissolve(Actor actor, MemberId id);
}
