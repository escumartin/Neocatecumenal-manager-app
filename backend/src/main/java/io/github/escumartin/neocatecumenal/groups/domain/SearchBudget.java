package io.github.escumartin.neocatecumenal.groups.domain;

import java.time.Duration;
import java.util.Objects;
import java.util.function.LongSupplier;

public record SearchBudget(Duration limit, long maxIterations, LongSupplier nanoTime) {

    public SearchBudget {
        Objects.requireNonNull(limit);
        Objects.requireNonNull(nanoTime);
        if (limit.isNegative() || maxIterations < 1) {
            throw new GroupsDomainException("INVALID_SEARCH_BUDGET");
        }
    }

    public static SearchBudget iterations(long maxIterations) {
        return new SearchBudget(Duration.ofNanos(Long.MAX_VALUE), maxIterations, () -> 0L);
    }

    boolean timeSpent(long startNanos, long nowNanos) {
        return nowNanos - startNanos >= limit.toNanos();
    }
}
