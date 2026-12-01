package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Objects;

public record SearchOutcome(Draw best, DrawCost bestCost, DrawCost baselineCost) {

    public SearchOutcome {
        Objects.requireNonNull(best);
        Objects.requireNonNull(bestCost);
        Objects.requireNonNull(baselineCost);
    }

    public boolean avoidedEveryRepeat() {
        return bestCost.repeats() == 0;
    }

    public boolean improved() {
        return bestCost.compareTo(baselineCost) < 0;
    }
}
