package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import java.util.Objects;

public record EditEventCommand(long version, EventTitle title, EventSchedule schedule, EventPlace place,
        EventContentFields content, String timeFieldWithEndDate) {

    public EditEventCommand(long version, EventTitle title, EventSchedule schedule, EventPlace place,
            EventContentFields content) {
        this(version, title, schedule, place, content, null);
    }

    public EditEventCommand {
        Objects.requireNonNull(title);
        Objects.requireNonNull(schedule);
        Objects.requireNonNull(place);
        Objects.requireNonNull(content);
    }
}
