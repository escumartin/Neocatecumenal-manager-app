package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class SearchBudgetTest {

    @Test
    void aBudgetByIterationsNeverExpiresByTime() {
        SearchBudget budget = SearchBudget.iterations(10);

        assertThat(budget.maxIterations()).isEqualTo(10);
        assertThat(budget.timeSpent(0, 1_000_000_000_000L)).isFalse();
    }

    @Test
    void aBudgetByTimeExpiresWhenTheLimitHasPassed() {
        SearchBudget budget = new SearchBudget(Duration.ofMillis(5), Long.MAX_VALUE, System::nanoTime);

        assertThat(budget.timeSpent(100, 100 + 4_999_999)).isFalse();
        assertThat(budget.timeSpent(100, 100 + 5_000_000)).isTrue();
    }

    @Test
    void theIterationLimitMustBePositive() {
        assertThatThrownBy(() -> SearchBudget.iterations(0)).isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void theTimeLimitCannotBeNegative() {
        assertThatThrownBy(() -> new SearchBudget(Duration.ofMillis(-1), 1, System::nanoTime))
                .isInstanceOf(GroupsDomainException.class);
    }
}
