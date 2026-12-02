package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import java.util.List;

public record EventDetailsPage(List<EventDetails> items, int page, int size, long total) {

    public EventDetailsPage {
        items = List.copyOf(items);
    }
}
