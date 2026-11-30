package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GroupingPolicyTest {

    private final UUID own = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    private Requester requester(RequesterRole role) {
        return new Requester(role, own);
    }

    @Test
    void anAdministratorWithoutACommunityMustChooseOne() {
        assertThatThrownBy(() -> GroupingPolicy.resolveCommunity(requester(RequesterRole.ADMINISTRATOR),
                Optional.empty()))
                .isInstanceOfSatisfying(GroupsFieldInvalid.class, e -> {
                    assertThat(e.field()).isEqualTo("communityId");
                    assertThat(e.code()).isEqualTo("REQUIRED");
                });
    }

    @Test
    void anAdministratorUsesTheCommunityTheyAskFor() {
        assertThat(GroupingPolicy.resolveCommunity(requester(RequesterRole.ADMINISTRATOR), Optional.of(other)))
                .isEqualTo(other);
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void aRegisteredUserOrModeratorWithoutACommunityUsesTheirOwn(RequesterRole role) {
        assertThat(GroupingPolicy.resolveCommunity(requester(role), Optional.empty())).isEqualTo(own);
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void aRegisteredUserOrModeratorMayNameTheirOwnCommunity(RequesterRole role) {
        assertThat(GroupingPolicy.resolveCommunity(requester(role), Optional.of(own))).isEqualTo(own);
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void askingForAnotherCommunityIsForbiddenWhetherItExistsOrNot(RequesterRole role) {
        assertThatThrownBy(() -> GroupingPolicy.resolveCommunity(requester(role), Optional.of(other)))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("FORBIDDEN"))
                .hasMessageNotContaining(other.toString())
                .hasMessageNotContaining(own.toString());
    }

    @Test
    void fieldInvalidIsADomainException() {
        assertThat(new GroupsFieldInvalid("groupCount", "INVALID_FORMAT")).isInstanceOf(GroupsDomainException.class);
    }
}
