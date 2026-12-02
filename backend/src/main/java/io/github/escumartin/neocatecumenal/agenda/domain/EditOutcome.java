package io.github.escumartin.neocatecumenal.agenda.domain;

public sealed interface EditOutcome {

    record TextsOnly() implements EditOutcome {
    }

    record Rescheduled(EventSchedule schedule, EventPlace place) implements EditOutcome {
    }

    record HolderChanged(CommunityId newHolder) implements EditOutcome {
    }
}
