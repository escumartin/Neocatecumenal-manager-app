package io.github.escumartin.neocatecumenal.agenda.domain;

public class ConvivenceMonthTaken extends RuntimeException {

    private final EventId existingEventId;

    public ConvivenceMonthTaken(EventId existingEventId) {
        this.existingEventId = existingEventId;
    }

    public EventId existingEventId() {
        return existingEventId;
    }
}
