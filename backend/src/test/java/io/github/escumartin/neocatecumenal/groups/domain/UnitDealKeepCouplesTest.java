package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class UnitDealKeepCouplesTest {

    private static RandomGenerator seeded() {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(20260301L);
    }

    private static List<GroupMember> roster(int couples, int singles) {
        List<GroupMember> roster = new ArrayList<>();
        for (int index = 0; index < couples; index++) {
            roster.addAll(GroupMembers.couple(String.format("Wife%03d", index), String.format("Husband%03d", index)));
        }
        for (int index = 0; index < singles; index++) {
            roster.add(GroupMembers.member(String.format("Single%03d", index)));
        }
        return roster;
    }

    private static Draw deal(List<GroupMember> roster, int groups, RandomGenerator random) {
        return UnitDeal.deal(roster, new GroupCount(groups), SplitMode.KEEP_COUPLES, random);
    }

    private static Map<MemberRef, Integer> groupOf(Draw draw) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        draw.groups().forEach(group -> group.members().forEach(member -> groupOf.put(member.id(), group.number())));
        return groupOf;
    }

    private static int spread(List<Integer> values) {
        return values.stream().mapToInt(Integer::intValue).max().orElse(0)
                - values.stream().mapToInt(Integer::intValue).min().orElse(0);
    }

    private static List<Integer> couplesPerGroup(Draw draw) {
        return draw.groups().stream().map(group -> (int) Unit.fromRoster(group.members()).stream()
                .filter(Unit.Couple.class::isInstance).count()).toList();
    }

    private static List<Integer> sizes(Draw draw) {
        return draw.groups().stream().map(group -> group.members().size()).toList();
    }

    @Test
    void everyCombinationOfCouplesSinglesAndGroupsGivesAValidDeal() {
        RandomGenerator random = seeded();
        for (int members = 0; members <= 80; members++) {
            for (int couples = 0; couples <= members / 2; couples++) {
                int singles = members - 2 * couples;
                List<GroupMember> roster = roster(couples, singles);
                for (int count = GroupCount.MIN; count <= GroupCount.MAX; count++) {
                    Draw draw = deal(roster, count, random);

                    assertThat(draw.mode()).isEqualTo(SplitMode.KEEP_COUPLES);
                    assertThat(draw.groups()).extracting(Group::number)
                            .containsExactlyElementsOf(IntStream.rangeClosed(1, count).boxed().toList());
                    List<GroupMember> placed = draw.groups().stream().flatMap(group -> group.members().stream())
                            .toList();
                    assertThat(placed).containsExactlyInAnyOrderElementsOf(roster);
                    Map<MemberRef, Integer> groupOf = groupOf(draw);
                    roster.stream().filter(member -> member.spouse().isPresent()).forEach(member ->
                            assertThat(groupOf.get(member.id())).isEqualTo(groupOf.get(member.spouse().orElseThrow())));
                    assertThat(spread(couplesPerGroup(draw))).isLessThanOrEqualTo(1);
                    int remainder = couples % count;
                    boolean singlesAreMissing = remainder > 0 && singles < count - remainder;
                    if (singlesAreMissing) {
                        assertThat(spread(sizes(draw))).isEqualTo(2);
                    } else {
                        assertThat(spread(sizes(draw))).isLessThanOrEqualTo(1);
                    }
                    assertThat(draw.unevenSizes()).isEqualTo(singlesAreMissing);
                }
            }
        }
    }

    @Test
    void eightCouplesAndEightSinglesInFourGroupsGiveTwoCouplesAndTwoSinglesEach() {
        Draw draw = deal(roster(8, 8), 4, seeded());

        assertThat(couplesPerGroup(draw)).containsOnly(2);
        assertThat(sizes(draw)).containsOnly(6);
        assertThat(draw.unevenSizes()).isFalse();
    }

    @Test
    void fewerCouplesThanGroupsNeverPutTwoCouplesTogether() {
        Draw draw = deal(roster(5, 0), 6, seeded());

        assertThat(couplesPerGroup(draw)).containsExactlyInAnyOrder(1, 1, 1, 1, 1, 0);
    }

    @Test
    void fewerUnitsThanGroupsPutEachUnitInADifferentGroupAndLeaveTheRestEmpty() {
        RandomGenerator random = seeded();
        for (int attempt = 0; attempt < 200; attempt++) {
            Draw draw = deal(roster(1, 2), 6, random);

            assertThat(draw.groups().stream().filter(group -> !group.members().isEmpty())).hasSize(3);
            assertThat(draw.groups().stream().filter(group -> group.members().isEmpty())).hasSize(3);
            assertThat(sizes(draw)).containsExactlyInAnyOrder(2, 1, 1, 0, 0, 0);
        }
    }

    @Test
    void aCommunityOfOnlyCouplesStaysTogether() {
        Draw draw = deal(roster(6, 0), 4, seeded());

        assertThat(sizes(draw)).containsExactlyInAnyOrder(4, 4, 2, 2);
        assertThat(couplesPerGroup(draw)).containsExactlyInAnyOrder(2, 2, 1, 1);
        assertThat(draw.unevenSizes()).isTrue();
    }

    @Test
    void aSingleCoupleInTwoGroupsLeavesOneGroupEmptyAndIsMarkedUneven() {
        Draw draw = deal(roster(1, 0), 2, seeded());

        assertThat(sizes(draw)).containsExactlyInAnyOrder(2, 0);
        assertThat(draw.unevenSizes()).isTrue();
    }

    @Test
    void threeCouplesWithoutSinglesInTwoGroupsGiveFourAndTwoMarkedUneven() {
        Draw draw = deal(roster(3, 0), 2, seeded());

        assertThat(sizes(draw)).containsExactlyInAnyOrder(4, 2);
        assertThat(draw.unevenSizes()).isTrue();
    }

    @Test
    void threeCouplesAndOneSingleInTwoGroupsGiveFourAndThreeWithoutTheWarning() {
        Draw draw = deal(roster(3, 1), 2, seeded());

        assertThat(sizes(draw)).containsExactlyInAnyOrder(4, 3);
        assertThat(draw.unevenSizes()).isFalse();
    }

    @Test
    void theGroupThatReceivesTheExtraCoupleChangesBetweenDeals() {
        RandomGenerator random = seeded();
        Set<Integer> groupsWithTheLargerSize = new HashSet<>();
        for (int attempt = 0; attempt < 200; attempt++) {
            Draw draw = deal(roster(3, 0), 2, random);
            groupsWithTheLargerSize.add(draw.groups().get(0).members().size());
        }

        assertThat(groupsWithTheLargerSize).containsExactlyInAnyOrder(2, 4);
    }

    @Test
    void sameSeedGivesTheSameDeal() {
        List<GroupMember> roster = roster(7, 9);

        Draw first = UnitDeal.deal(roster, new GroupCount(5), SplitMode.KEEP_COUPLES,
                RandomGeneratorFactory.of("L64X128MixRandom").create(3L));
        Draw second = UnitDeal.deal(roster, new GroupCount(5), SplitMode.KEEP_COUPLES,
                RandomGeneratorFactory.of("L64X128MixRandom").create(3L));

        assertThat(first).isEqualTo(second);
    }
}
