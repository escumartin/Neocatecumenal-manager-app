package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PendingDrawTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

    private static Map<MemberRef, Integer> placed(int... groups) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int group : groups) {
            groupOf.put(new MemberRef(UUID.randomUUID()), group);
        }
        return groupOf;
    }

    @Test
    void aDrawWithoutMembersIsValid() {
        assertThat(new PendingDraw(UUID.randomUUID(), UUID.randomUUID(), NOW, 3, Map.of()).groupOf()).isEmpty();
    }

    @Test
    void theGroupCountMustBeInTheSupportedRange() {
        assertThatThrownBy(() -> new PendingDraw(UUID.randomUUID(), UUID.randomUUID(), NOW, 1, placed(1)))
                .isInstanceOf(GroupsDomainException.class);
        assertThatThrownBy(() -> new PendingDraw(UUID.randomUUID(), UUID.randomUUID(), NOW, 21, placed(1)))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aGroupNumberOutsideTheDrawIsRejected() {
        assertThatThrownBy(() -> new PendingDraw(UUID.randomUUID(), UUID.randomUUID(), NOW, 3, placed(1, 4)))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void theMembersAreCopiedDefensively() {
        Map<MemberRef, Integer> groupOf = placed(1, 2);
        PendingDraw pending = new PendingDraw(UUID.randomUUID(), UUID.randomUUID(), NOW, 3, groupOf);

        groupOf.clear();

        assertThat(pending.groupOf()).hasSize(2);
    }
}
