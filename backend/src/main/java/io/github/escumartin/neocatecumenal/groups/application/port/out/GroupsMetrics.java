package io.github.escumartin.neocatecumenal.groups.application.port.out;

import java.time.Duration;

public interface GroupsMetrics {

    enum MarkOutcome { CREATED, EXISTING, EXPIRED }

    enum DeleteOutcome { DELETED, NOT_FOUND }

    enum SearchResult { NO_HISTORY, NO_REPEATS, IMPROVED, UNCHANGED }

    void drawMarked(MarkOutcome outcome);

    void drawDeleted(DeleteOutcome outcome);

    void historyPurged(int draws);

    void drawSearched(SearchResult result, Duration elapsed);
}
