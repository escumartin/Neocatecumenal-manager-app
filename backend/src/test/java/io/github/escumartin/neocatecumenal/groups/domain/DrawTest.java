package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
                .mapToObj(index -> index % 3 == 0 ? GroupMembers.member(String.format("Given%03d", index))
                        : GroupMembers.member(String.format("Given%03d", index), String.format("Family%03d", index)))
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
        GroupMember twin = GroupMembers.member("Eva", "Ruiz");
        GroupMember sameNameTwin = GroupMembers.member("Eva", "Ruiz");
        List<GroupMember> roster = List.of(twin, sameNameTwin, GroupMembers.member("Luis"));

        Draw draw = Draw.of(roster, new GroupCount(2), seeded());

        assertThat(allMembers(draw)).containsExactlyInAnyOrderElementsOf(roster);
        assertThat(allMembers(draw).stream().filter(member -> member.givenName().equals("Eva"))).hasSize(2);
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
        List<GroupMember> members = roster(23);
        Draw first = Draw.of(members, new GroupCount(5), RandomGeneratorFactory.of("L64X128MixRandom").create(7L));
        Draw second = Draw.of(members, new GroupCount(5), RandomGeneratorFactory.of("L64X128MixRandom").create(7L));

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

    private static Group groupOf(int number, List<GroupMember> members) {
        return new Group(number, members);
    }

    private static List<GroupMember> singles(int size) {
        return IntStream.range(0, size).mapToObj(index -> GroupMembers.member("Single" + index)).toList();
    }

    @SafeVarargs
    private static List<GroupMember> joined(List<GroupMember>... parts) {
        List<GroupMember> all = new ArrayList<>();
        for (List<GroupMember> part : parts) {
            all.addAll(part);
        }
        return all;
    }

    @Test
    void aDrawDefaultsToKeepingCouplesWithoutTheUnevenFlagWhenSizesAreBalanced() {
        Draw draw = new Draw(List.of(group(1, 3), group(2, 2)));

        assertThat(draw.mode()).isEqualTo(SplitMode.KEEP_COUPLES);
        assertThat(draw.unevenSizes()).isFalse();
    }

    @Test
    void keepingCouplesAcceptsTheLargerGroupHoldingOneMoreCoupleAndFlagsTheUnevenSizes() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");

        Draw draw = new Draw(List.of(groupOf(1, couple), groupOf(2, List.of())));

        assertThat(draw.unevenSizes()).isTrue();
    }

    @Test
    void theUnevenFlagMustMatchASizeDifferenceOfTwo() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");
        List<Group> groups = List.of(groupOf(1, couple), groupOf(2, List.of()));

        assertThatThrownBy(() -> new Draw(groups, SplitMode.KEEP_COUPLES, false))
                .isInstanceOf(GroupsDomainException.class);
        assertThatThrownBy(() -> new Draw(List.of(group(1, 3), group(2, 2)), SplitMode.KEEP_COUPLES, true))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void aSizeDifferenceOfTwoNeedsACoupleToExplainIt() {
        assertThatThrownBy(() -> new Draw(List.of(group(1, 4), group(2, 2)), SplitMode.KEEP_COUPLES, true))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void keepingCouplesRejectsAGroupThatSeparatesASpousePair() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");

        assertThatThrownBy(() -> new Draw(List.of(groupOf(1, List.of(couple.get(0))),
                groupOf(2, List.of(couple.get(1)))), SplitMode.KEEP_COUPLES, false))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void keepingCouplesRejectsCoupleCountsThatDifferByMoreThanOne() {
        List<GroupMember> first = GroupMembers.couple("Ana", "Luis");
        List<GroupMember> second = GroupMembers.couple("Eva", "Pepe");
        List<GroupMember> third = GroupMembers.couple("Rosa", "Juan");

        assertThatThrownBy(() -> new Draw(List.of(groupOf(1, joined(first, second, third)), groupOf(2, List.of())),
                SplitMode.KEEP_COUPLES, true)).isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void separatingCouplesAcceptsSpousesInDifferentGroups() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");

        Draw draw = new Draw(List.of(groupOf(1, List.of(couple.get(0))), groupOf(2, List.of(couple.get(1)))),
                SplitMode.SEPARATE_COUPLES, false);

        assertThat(draw.mode()).isEqualTo(SplitMode.SEPARATE_COUPLES);
    }

    @Test
    void separatingCouplesRejectsSpousesInTheSameGroup() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");

        assertThatThrownBy(() -> new Draw(List.of(groupOf(1, couple), groupOf(2, List.of())),
                SplitMode.SEPARATE_COUPLES, false)).isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void separatingCouplesRejectsSizesThatDifferByMoreThanOne() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");
        List<Group> groups = List.of(groupOf(1, joined(List.of(couple.get(0)), singles(2))),
                groupOf(2, List.of(couple.get(1))));

        assertThatThrownBy(() -> new Draw(groups, SplitMode.SEPARATE_COUPLES, false))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void separatingCouplesRejectsMarriedCountsThatDifferByMoreThanOne() {
        List<GroupMember> first = GroupMembers.couple("Ana", "Luis");
        List<GroupMember> second = GroupMembers.couple("Eva", "Pepe");
        List<Group> groups = List.of(groupOf(1, List.of(first.get(0), second.get(0))),
                groupOf(2, List.of(first.get(1), second.get(1))), groupOf(3, singles(2)));

        assertThatThrownBy(() -> new Draw(groups, SplitMode.SEPARATE_COUPLES, false))
                .isInstanceOf(GroupsDomainException.class);
    }

    @Test
    void spousesThatSharedAGroupAreListedTogetherAtThePositionOfTheOneWhoComesFirst() {
        RandomGenerator random = seeded();
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");
        List<GroupMember> roster = joined(List.of(GroupMembers.member("Bea")), List.of(couple.get(0)),
                List.of(GroupMembers.member("Eva")), List.of(GroupMembers.member("Hugo")), List.of(couple.get(1)),
                List.of(GroupMembers.member("Zoe")));
        for (int attempt = 0; attempt < 200; attempt++) {
            Draw draw = UnitDeal.deal(roster, new GroupCount(2), SplitMode.KEEP_COUPLES, random);

            Group shared = draw.groups().stream().filter(group -> group.members().contains(couple.get(0)))
                    .findFirst().orElseThrow();
            int position = shared.members().indexOf(couple.get(0));
            assertThat(shared.members().get(position + 1)).isEqualTo(couple.get(1));
            List<GroupMember> others = shared.members().stream().filter(member -> !couple.contains(member)).toList();
            assertThat(others.stream().map(roster::indexOf).toList()).isSorted();
            long before = others.stream().filter(member -> roster.indexOf(member) < roster.indexOf(couple.get(0)))
                    .count();
            assertThat(position).isEqualTo((int) before);
        }
    }

    @Test
    void aMemberCarriesOnlyTheNameTheSurnamesTheIdAndTheSpouseReference() {
        assertThat(Arrays.stream(GroupMember.class.getRecordComponents()).map(component ->
                component.getName())).containsExactly("id", "givenName", "surnames", "spouse");
    }
}
