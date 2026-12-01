package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class SearchOutcomeTest {

    private final Draw draw = new Draw(List.of(new Group(1, List.of(GroupMembers.member("A"))),
            new Group(2, List.of(GroupMembers.member("B")))));

    private SearchOutcome outcome(DrawCost best, DrawCost baseline) {
        return new SearchOutcome(draw, best, baseline);
    }

    @Test
    void aBestDrawWithoutRepeatsAvoidsEveryRepeat() {
        assertThat(outcome(new DrawCost(0, 5), new DrawCost(2, 9)).avoidedEveryRepeat()).isTrue();
        assertThat(outcome(new DrawCost(1, 5), new DrawCost(2, 9)).avoidedEveryRepeat()).isFalse();
    }

    @Test
    void aBestDrawCheaperThanTheBaselineIsAnImprovement() {
        assertThat(outcome(new DrawCost(1, 5), new DrawCost(2, 9)).improved()).isTrue();
        assertThat(outcome(new DrawCost(2, 4), new DrawCost(2, 9)).improved()).isTrue();
    }

    @Test
    void aBestDrawAsCostlyAsTheBaselineIsNotAnImprovement() {
        assertThat(outcome(new DrawCost(2, 9), new DrawCost(2, 9)).improved()).isFalse();
    }
}
