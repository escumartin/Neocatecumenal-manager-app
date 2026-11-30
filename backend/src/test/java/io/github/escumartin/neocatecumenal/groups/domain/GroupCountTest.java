package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GroupCountTest {

    @Test
    void theRangeConstantsAreTwoAndTwenty() {
        assertThat(GroupCount.MIN).isEqualTo(2);
        assertThat(GroupCount.MAX).isEqualTo(20);
    }

    @ParameterizedTest
    @ValueSource(ints = {GroupCount.MIN, 3, 10, GroupCount.MAX})
    void valuesInsideTheRangeAreAccepted(int value) {
        assertThat(new GroupCount(value).value()).isEqualTo(value);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 0, -1, -20, 21, 100, Integer.MAX_VALUE, Integer.MIN_VALUE})
    void valuesOutsideTheRangeAreRejectedAsInvalidFormat(int value) {
        assertThatThrownBy(() -> new GroupCount(value)).isInstanceOfSatisfying(GroupsFieldInvalid.class, e -> {
            assertThat(e.field()).isEqualTo("groupCount");
            assertThat(e.code()).isEqualTo("INVALID_FORMAT");
        });
    }
}
