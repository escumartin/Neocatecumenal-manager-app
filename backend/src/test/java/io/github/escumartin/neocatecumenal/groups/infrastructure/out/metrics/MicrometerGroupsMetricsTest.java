package io.github.escumartin.neocatecumenal.groups.infrastructure.out.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics.DeleteOutcome;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics.MarkOutcome;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics.SearchResult;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MicrometerGroupsMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MicrometerGroupsMetrics metrics = new MicrometerGroupsMetrics(registry);

    @ParameterizedTest
    @EnumSource(MarkOutcome.class)
    void everyMarkOutcomeIsCountedUnderItsLowercaseResult(MarkOutcome outcome) {
        metrics.drawMarked(outcome);
        metrics.drawMarked(outcome);

        assertThat(registry.get("groups.draw.marked").tag("result", outcome.name().toLowerCase()).counter().count())
                .isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(DeleteOutcome.class)
    void everyDeleteOutcomeIsCountedUnderItsLowercaseResult(DeleteOutcome outcome) {
        metrics.drawDeleted(outcome);

        assertThat(registry.get("groups.draw.deleted").tag("result", outcome.name().toLowerCase()).counter().count())
                .isEqualTo(1);
    }

    @Test
    void thePurgedDrawsAreAddedUp() {
        metrics.historyPurged(3);
        metrics.historyPurged(2);

        assertThat(registry.get("groups.history.purged").counter().count()).isEqualTo(5);
    }

    @Test
    void nothingPurgedDoesNotMoveTheCounter() {
        metrics.historyPurged(0);

        assertThat(registry.get("groups.history.purged").counter().count()).isZero();
    }

    @ParameterizedTest
    @EnumSource(SearchResult.class)
    void aSearchIsCountedByOutcomeAndTimed(SearchResult result) {
        metrics.drawSearched(result, Duration.ofMillis(40));

        assertThat(registry.get("groups.draw.search").tag("outcome", result.name().toLowerCase()).counter().count())
                .isEqualTo(1);
        assertThat(registry.get("groups.draw.search.duration").timer().count()).isEqualTo(1);
        assertThat(registry.get("groups.draw.search.duration").timer().totalTime(TimeUnit.MILLISECONDS))
                .isEqualTo(40);
    }

    @Test
    void onlyTheClosedSetOfTagsIsEverUsed() {
        for (MarkOutcome outcome : MarkOutcome.values()) {
            metrics.drawMarked(outcome);
        }
        for (DeleteOutcome outcome : DeleteOutcome.values()) {
            metrics.drawDeleted(outcome);
        }
        for (SearchResult result : SearchResult.values()) {
            metrics.drawSearched(result, Duration.ofMillis(1));
        }
        metrics.historyPurged(1);

        assertThat(registry.getMeters().stream().map(Meter::getId).flatMap(id -> id.getTags().stream())
                .map(Tag::getKey).collect(Collectors.toSet()))
                .isSubsetOf(Set.of("result", "outcome"));
    }
}
