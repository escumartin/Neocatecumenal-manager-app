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

class UnitDealSeparateCouplesTest {

    private static RandomGenerator seeded() {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(20260302L);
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
        return UnitDeal.deal(roster, new GroupCount(groups), SplitMode.SEPARATE_COUPLES, random);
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

    private static List<Integer> marriedPerGroup(Draw draw) {
        return draw.groups().stream()
                .map(group -> (int) group.members().stream().filter(member -> member.spouse().isPresent()).count())
                .toList();
    }

    private static List<Integer> sizes(Draw draw) {
        return draw.groups().stream().map(group -> group.members().size()).toList();
    }

    @Test
    void everyCombinationOfCouplesSinglesAndGroupsSeparatesTheCouplesAndBalancesTheGroups() {
        RandomGenerator random = seeded();
        for (int members = 0; members <= 80; members++) {
            for (int couples = 0; couples <= members / 2; couples++) {
                int singles = members - 2 * couples;
                List<GroupMember> roster = roster(couples, singles);
                for (int count = GroupCount.MIN; count <= GroupCount.MAX; count++) {
                    Draw draw = deal(roster, count, random);

                    assertThat(draw.groups()).extracting(Group::number)
                            .containsExactlyElementsOf(IntStream.rangeClosed(1, count).boxed().toList());
                    List<GroupMember> placed = draw.groups().stream().flatMap(group -> group.members().stream())
                            .toList();
                    assertThat(placed).containsExactlyInAnyOrderElementsOf(roster);
                    Map<MemberRef, Integer> groupOf = groupOf(draw);
                    roster.stream().filter(member -> member.spouse().isPresent()).forEach(member ->
                            assertThat(groupOf.get(member.id()))
                                    .isNotEqualTo(groupOf.get(member.spouse().orElseThrow())));
                    assertThat(spread(sizes(draw))).isLessThanOrEqualTo(1);
                    assertThat(spread(marriedPerGroup(draw))).isLessThanOrEqualTo(1);
                    assertThat(draw.unevenSizes()).isFalse();
                }
            }
        }
    }

    @Test
    void theDrawCarriesTheSeparateCouplesModeWhenThereAreCouples() {
        Draw draw = deal(roster(2, 2), 2, seeded());

        assertThat(draw.mode()).isEqualTo(SplitMode.SEPARATE_COUPLES);
    }

    @Test
    void threeCouplesWithoutSinglesInTwoGroupsGiveThreeAndThreeWithOneSpouseOfEachCoupleInEveryGroup() {
        Draw draw = deal(roster(3, 0), 2, seeded());

        assertThat(sizes(draw)).containsOnly(3);
        assertThat(marriedPerGroup(draw)).containsOnly(3);
    }

    @Test
    void aSingleCoupleInTwoGroupsPutsOneSpouseInEachGroup() {
        Draw draw = deal(roster(1, 0), 2, seeded());

        assertThat(sizes(draw)).containsOnly(1);
    }

    @Test
    void singlesGoToTheGroupsWithFewerPeople() {
        Draw draw = deal(roster(1, 4), 3, seeded());

        assertThat(sizes(draw)).containsExactlyInAnyOrder(2, 2, 2);
    }

    @Test
    void theGroupThatReceivesTheFirstSpouseChangesBetweenDeals() {
        RandomGenerator random = seeded();
        List<GroupMember> roster = roster(1, 0);
        Set<Integer> groupsOfTheFirstSpouse = new HashSet<>();
        for (int attempt = 0; attempt < 200; attempt++) {
            groupsOfTheFirstSpouse.add(groupOf(deal(roster, 2, random)).get(roster.get(0).id()));
        }

        assertThat(groupsOfTheFirstSpouse).containsExactlyInAnyOrder(1, 2);
    }

    @Test
    void sameSeedGivesTheSameDeal() {
        List<GroupMember> roster = roster(7, 9);

        Draw first = UnitDeal.deal(roster, new GroupCount(5), SplitMode.SEPARATE_COUPLES,
                RandomGeneratorFactory.of("L64X128MixRandom").create(3L));
        Draw second = UnitDeal.deal(roster, new GroupCount(5), SplitMode.SEPARATE_COUPLES,
                RandomGeneratorFactory.of("L64X128MixRandom").create(3L));

        assertThat(first).isEqualTo(second);
    }
}
