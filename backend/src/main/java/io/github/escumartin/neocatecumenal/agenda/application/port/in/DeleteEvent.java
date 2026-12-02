package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;

public interface DeleteEvent {

    void delete(Actor actor, EventId id, EditScope scope);
}
