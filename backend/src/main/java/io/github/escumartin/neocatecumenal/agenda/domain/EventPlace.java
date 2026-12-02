package io.github.escumartin.neocatecumenal.agenda.domain;

public sealed interface EventPlace {

    record NoPlace() implements EventPlace {
    }

    record RoomPlace(RoomId roomId) implements EventPlace {
    }

    record VenuePlace(VenueId venueId, VenueKind kind) implements EventPlace {
    }
}
