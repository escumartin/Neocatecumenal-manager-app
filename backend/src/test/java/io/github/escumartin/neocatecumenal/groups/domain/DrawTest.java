package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DrawTest {

    private static RandomGenerator seeded() {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(20260101L);
    }

    private static List<GroupMember> roster(int size) {
        return IntStream.range(0, size)
                .mapToObj(index -> new GroupMember(String.format("Given%03d", index),
                        index % 3 == 0 ? Optional.empty() : Optional.of(String.format("Family%03d", index))))
                .toList();
    }

    private static List<GroupMember> allMembers(Draw draw) {
        return draw.groups().stream().flatMap(group -> group.members().stream()).toList();
    }

    @Test
    void everySizeOfRosterAndEveryGroupCountGivesAValidSplit() {
        RandomGenerator random = seeded();
        for (int members = 0; members <= 80; members++) {
            List<GroupMember> roster = roster(members);
            for (int count = GroupCount.MIN; count <= GroupCount.MAX; count++) {
                Draw draw = Draw.of(roster, new GroupCount(count), random);

                assertThat(draw.groups()).extracting(Group::number)
                        .containsExactlyElementsOf(IntStream.rangeClosed(1, count).boxed().toList());
                assertThat(allMembers(draw)).containsExactlyInAnyOrderElementsOf(roster);
                List<Integer> sizes = draw.groups().stream().map(group -> group.members().size()).toList();
                int max = sizes.stream().mapToInt(Integer::intValue).max().orElseThrow();
                int min = sizes.stream().mapToInt(Integer::intValue).min().orElseThrow();
                assertThat(max - min).isLessThanOrEqualTo(1);
                if (members < count) {
                    assertThat(sizes.stream().filter(size -> size == 1).count()).isEqualTo(members);
                    assertThat(sizes.stream().filter(size -> size == 0).count()).isEqualTo(count - members);
                }
            }
        }
    }

    @Test
    void homonymousMembersAreBothKept() {
        GroupMember twin = new GroupMember("Eva", Optional.of("Ruiz"));
        List<GroupMember> roster = List.of(twin, twin, new GroupMember("Luis", Optional.empty()));

        Draw draw = Draw.of(roster, new GroupCount(2), seeded());

        assertThat(allMembers(draw)).containsExactlyInAnyOrderElementsOf(roster);
        assertThat(allMembers(draw).stream().filter(twin::equals)).hasSize(2);
    }

    @Test
    void membersInsideEachGroupKeepTheRosterOrder() {
        RandomGenerator random = seeded();
        List<GroupMember> roster = roster(37);
        for (int attempt = 0; attempt < 200; attempt++) {
            Draw draw = Draw.of(roster, new GroupCount(GroupCount.MIN + attempt % 19), random);

            for (Group group : draw.groups()) {
                List<Integer> positions = new ArrayList<>();
                group.members().forEach(member -> positions.add(roster.indexOf(member)));
                assertThat(positions).isSorted();
            }
        }
    }

    @Test
    void anEmptyRosterGivesEmptyGroups() {
        Draw draw = Draw.of(List.of(), new GroupCount(5), seeded());

        assertThat(draw.groups()).hasSize(5).allSatisfy(group -> assertThat(group.members()).isEmpty());
    }

    @Test
    void theGeneratorIsOnlyTakenFromTheArgument() {
        Draw first = Draw.of(roster(23), new GroupCount(5), RandomGeneratorFactory.of("L64X128MixRandom").create(7L));
        Draw second = Draw.of(roster(23), new GroupCount(5), RandomGeneratorFactory.of("L64X128MixRandom").create(7L));

        assertThat(first).isEqualTo(second);
    }

    @Test
    void twentyThreeMembersInFiveGroupsGiveFiveFiveFiveFourFour() {
        Draw draw = Draw.of(roster(23), new GroupCount(5), seeded());

        assertThat(draw.groups().stream().map(group -> group.members().size()).sorted().toList())
                .containsExactly(4, 4, 5, 5, 5);
    }

    @Test
    void groupsAndMembersAreImmutable() {
        Draw draw = Draw.of(roster(5), new GroupCount(2), seeded());

        assertThatThrownBy(() -> draw.groups().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> draw.groups().get(0).members().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private static Group group(int number, int size) {
        return new Group(number, roster(size));
    }

    @Test
    void aDrawWithoutGroupsIsRejected() {
        assertThatThrownBy(() -> new Draw(List.of())).isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aDrawWhoseGroupNumbersHaveGapsIsRejected() {
        assertThatThrownBy(() -> new Draw(List.of(group(1, 2), group(3, 2))))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aDrawWhoseGroupNumbersDoNotStartAtOneIsRejected() {
        assertThatThrownBy(() -> new Draw(List.of(group(2, 2), group(3, 2))))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aDrawWhoseGroupSizesDifferByMoreThanOneIsRejected() {
        assertThatThrownBy(() -> new Draw(List.of(group(1, 5), group(2, 3))))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aBalancedDrawBuiltDirectlyIsAccepted() {
        assertThat(new Draw(List.of(group(1, 3), group(2, 2))).groups()).hasSize(2);
    }
}
