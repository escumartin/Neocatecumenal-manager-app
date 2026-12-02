package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;

public interface ListUpcomingEvents {

    EventDetailsPage list(Actor actor, CommunityId requestedCommunity, int page, int size);
}
