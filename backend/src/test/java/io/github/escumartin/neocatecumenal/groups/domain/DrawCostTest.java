package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DrawCostTest {

    @Test
    void fewerRepeatsAlwaysWinOverRecency() {
        assertThat(new DrawCost(1, 100)).isLessThan(new DrawCost(2, 0));
    }

    @Test
    void recencyBreaksTiesOnRepeats() {
        assertThat(new DrawCost(2, 3)).isLessThan(new DrawCost(2, 4));
    }

    @Test
    void equalCostsCompareEqual() {
        assertThat(new DrawCost(2, 3)).isEqualByComparingTo(new DrawCost(2, 3));
    }

    @Test
    void zeroCostIsTheBest() {
        assertThat(new DrawCost(0, 0)).isLessThan(new DrawCost(0, 1));
    }
}
