package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;

public interface CreateEvent {

    EventDetails create(Actor actor, CommunityId requestedCommunity, EventType type, EventTitle title,
            EventSchedule schedule, EventPlace place, EventContent content);

    EventDetails create(Actor actor, CommunityId requestedCommunity, EventType type, EventTitle title,
            EventSchedule schedule, EventPlace place, EventContentFields content);
}
