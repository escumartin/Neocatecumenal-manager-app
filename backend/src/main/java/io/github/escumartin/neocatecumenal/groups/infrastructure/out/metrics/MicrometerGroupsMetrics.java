package io.github.escumartin.neocatecumenal.groups.infrastructure.out.metrics;

import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public class MicrometerGroupsMetrics implements GroupsMetrics {

    private final Map<MarkOutcome, Counter> marked = new EnumMap<>(MarkOutcome.class);
    private final Map<DeleteOutcome, Counter> deleted = new EnumMap<>(DeleteOutcome.class);
    private final Map<SearchResult, Counter> searched = new EnumMap<>(SearchResult.class);
    private final Counter purged;
    private final Timer searchTime;

    public MicrometerGroupsMetrics(MeterRegistry registry) {
        for (MarkOutcome outcome : MarkOutcome.values()) {
            marked.put(outcome, registry.counter("groups.draw.marked", "result", label(outcome)));
        }
        for (DeleteOutcome outcome : DeleteOutcome.values()) {
            deleted.put(outcome, registry.counter("groups.draw.deleted", "result", label(outcome)));
        }
        for (SearchResult result : SearchResult.values()) {
            searched.put(result, registry.counter("groups.draw.search", "outcome", label(result)));
        }
        purged = registry.counter("groups.history.purged");
        searchTime = registry.timer("groups.draw.search.duration");
    }

    @Override
    public void drawMarked(MarkOutcome outcome) {
        marked.get(outcome).increment();
    }

    @Override
    public void drawDeleted(DeleteOutcome outcome) {
        deleted.get(outcome).increment();
    }

    @Override
    public void historyPurged(int draws) {
        if (draws > 0) {
            purged.increment(draws);
        }
    }

    @Override
    public void drawSearched(SearchResult result, Duration elapsed) {
        searched.get(result).increment();
        searchTime.record(elapsed);
    }

    private static String label(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
