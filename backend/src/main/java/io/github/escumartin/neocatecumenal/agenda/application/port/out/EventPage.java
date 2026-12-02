package io.github.escumartin.neocatecumenal.agenda.application.port.out;

import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import java.util.List;

public record EventPage(List<Event> items, int page, int size, long total) {

    public EventPage {
        items = List.copyOf(items);
    }
}
