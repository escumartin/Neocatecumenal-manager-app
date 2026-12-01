package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UsedDrawTest {

    private static final Instant NOW = Instant.parse("2026-11-25T10:00:00Z");

    private static Map<MemberRef, Integer> placed(int... groups) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int group : groups) {
            groupOf.put(new MemberRef(UUID.randomUUID()), group);
        }
        return groupOf;
    }

    private static UsedDraw draw(int groupCount, Map<MemberRef, Integer> groupOf) {
        return new UsedDraw(UUID.randomUUID(), UUID.randomUUID(), groupCount, NOW, groupOf);
    }

    @Test
    void aDrawWithTwoMembersIsValid() {
        assertThat(draw(3, placed(1, 2)).groupOf()).hasSize(2);
    }

    @Test
    void aDrawNeedsAtLeastTwoMembers() {
        assertThatThrownBy(() -> draw(3, placed(1))).isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aGroupNumberOutsideTheDrawIsRejected() {
        assertThatThrownBy(() -> draw(3, placed(1, 4))).isInstanceOf(GroupsDomainException.class);
        assertThatThrownBy(() -> draw(3, placed(1, 0))).isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void theGroupCountMustBeBetweenTwoAndTwenty() {
        assertThatThrownBy(() -> draw(1, placed(1, 1))).isInstanceOf(GroupsDomainException.class);
        assertThatThrownBy(() -> draw(21, placed(1, 2))).isInstanceOf(GroupsDomainException.class);
        assertThat(draw(20, placed(1, 20)).groupCount()).isEqualTo(20);
    }

    @Test
    void theDrawKeepsItsOwnCopyOfTheMembers() {
        Map<MemberRef, Integer> groupOf = placed(1, 2);
        UsedDraw draw = draw(3, groupOf);

        groupOf.put(new MemberRef(UUID.randomUUID()), 3);

        assertThat(draw.groupOf()).hasSize(2);
    }

    @Test
    void theMembersCanBeAskedForTheirGroup() {
        MemberRef first = new MemberRef(UUID.randomUUID());
        MemberRef second = new MemberRef(UUID.randomUUID());
        UsedDraw draw = draw(3, Map.of(first, 1, second, 3));

        assertThat(draw.groupOf().get(second)).isEqualTo(3);
    }
}
