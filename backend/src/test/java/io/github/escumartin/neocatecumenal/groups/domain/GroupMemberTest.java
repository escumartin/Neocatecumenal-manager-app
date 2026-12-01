package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class GroupMemberTest {

    private static final MemberRef ID = new MemberRef(UUID.randomUUID());

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void aMissingGivenNameIsAnInternalErrorNotAFieldTheUserSent(String givenName) {
        assertThatThrownBy(() -> new GroupMember(ID, givenName, Optional.empty(), Optional.empty()))
                .isInstanceOf(GroupsDomainException.class)
                .isNotInstanceOf(GroupsFieldInvalid.class);
    }

    @Test
    void blankSurnamesAreDropped() {
        assertThat(new GroupMember(ID, "Ana", Optional.of(" "), Optional.empty()).surnames()).isEmpty();
    }

    @Test
    void aMemberNeedsAnId() {
        assertThatThrownBy(() -> new GroupMember(null, "Ana", Optional.empty(), Optional.empty()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void aMemberCannotBeItsOwnSpouse() {
        assertThatThrownBy(() -> new GroupMember(ID, "Ana", Optional.empty(), Optional.of(ID)))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void theSpouseIsKept() {
        MemberRef spouse = new MemberRef(UUID.randomUUID());

        assertThat(new GroupMember(ID, "Ana", Optional.empty(), Optional.of(spouse)).spouse()).contains(spouse);
    }

    @Test
    void aMemberRefNeedsAValue() {
        assertThatThrownBy(() -> new MemberRef(null)).isInstanceOf(NullPointerException.class);
    }
}
