package io.github.escumartin.neocatecumenal.groups.application;

import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

class RecordingGroupsMetrics implements GroupsMetrics {

    final List<MarkOutcome> marked = new ArrayList<>();
    final List<DeleteOutcome> deleted = new ArrayList<>();
    final List<SearchResult> searched = new ArrayList<>();
    final List<Duration> searchTimes = new ArrayList<>();
    int purged;

    @Override
    public void drawMarked(MarkOutcome outcome) {
        marked.add(outcome);
    }

    @Override
    public void drawDeleted(DeleteOutcome outcome) {
        deleted.add(outcome);
    }

    @Override
    public void historyPurged(int draws) {
        purged += draws;
    }

    @Override
    public void drawSearched(SearchResult result, Duration elapsed) {
        searched.add(result);
        searchTimes.add(elapsed);
    }
}
