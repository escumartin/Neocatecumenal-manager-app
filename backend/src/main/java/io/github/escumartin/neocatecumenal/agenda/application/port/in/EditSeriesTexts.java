package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;

public interface EditSeriesTexts {

    EventDetails edit(Actor actor, EventId id, EditSeriesTextsCommand command);
}
