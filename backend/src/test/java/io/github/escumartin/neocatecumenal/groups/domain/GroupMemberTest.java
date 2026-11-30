package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class GroupMemberTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void aMissingGivenNameIsAnInternalErrorNotAFieldTheUserSent(String givenName) {
        assertThatThrownBy(() -> new GroupMember(givenName, Optional.empty()))
                .isInstanceOf(GroupsDomainException.class)
                .isNotInstanceOf(GroupsFieldInvalid.class);
    }

    @Test
    void blankSurnamesAreDropped() {
        assertThat(new GroupMember("Ana", Optional.of(" ")).surnames()).isEmpty();
    }
}
