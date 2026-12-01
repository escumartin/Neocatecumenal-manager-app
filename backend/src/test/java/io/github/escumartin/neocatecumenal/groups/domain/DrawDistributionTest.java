package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DrawDistributionTest {

    private static final double TOLERANCE = 0.03;

    private static RandomGenerator seeded() {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(20260102L);
    }

    private static List<GroupMember> roster(int size) {
        return IntStream.range(0, size)
                .mapToObj(index -> GroupMembers.member("Given" + index))
                .toList();
    }

    @Test
    void everyMemberLandsInEveryGroupWithTheSameFrequency() {
        RandomGenerator random = seeded();
        List<GroupMember> roster = roster(12);
        int draws = 100_000;
        int[][] hits = new int[12][4];
        for (int draw = 0; draw < draws; draw++) {
            for (Group group : Draw.of(roster, new GroupCount(4), random).groups()) {
                for (GroupMember member : group.members()) {
                    hits[roster.indexOf(member)][group.number() - 1]++;
                }
            }
        }

        double expected = draws / 4.0;
        for (int member = 0; member < 12; member++) {
            for (int group = 0; group < 4; group++) {
                assertThat((double) hits[member][group]).isCloseTo(expected, within(expected * TOLERANCE));
            }
        }
    }

    @Test
    void threeMembersInTwoGroupsGiveTheSixLabelledSplitsWithEqualFrequency() {
        RandomGenerator random = seeded();
        List<GroupMember> roster = roster(3);
        int draws = 60_000;
        Map<String, Integer> splits = new HashMap<>();
        for (int draw = 0; draw < draws; draw++) {
            StringBuilder key = new StringBuilder();
            for (Group group : Draw.of(roster, new GroupCount(2), random).groups()) {
                key.append(group.number()).append(group.members().stream().map(member -> member.givenName())
                        .sorted().toList()).append(';');
            }
            splits.merge(key.toString(), 1, Integer::sum);
        }

        assertThat(splits).hasSize(6);
        double expected = draws / 6.0;
        assertThat(splits.values()).allSatisfy(count -> assertThat((double) count)
                .isCloseTo(expected, within(expected * TOLERANCE)));
    }

    @Test
    void theNumberOfTheLargerGroupIsUniformWhenThirteenMembersFillFourGroups() {
        RandomGenerator random = seeded();
        List<GroupMember> roster = roster(13);
        int draws = 100_000;
        int[] largest = new int[4];
        for (int draw = 0; draw < draws; draw++) {
            for (Group group : Draw.of(roster, new GroupCount(4), random).groups()) {
                if (group.members().size() == 4) {
                    largest[group.number() - 1]++;
                }
            }
        }

        double expected = draws / 4.0;
        for (int count : largest) {
            assertThat((double) count).isCloseTo(expected, within(expected * TOLERANCE));
        }
    }

    @Test
    void withoutCouplesTheCoupleKeepingDealReproducesTheOriginalAlgorithm() {
        List<GroupMember> roster = roster(17);
        for (long seed = 1; seed <= 50; seed++) {
            Draw original = Draw.of(roster, new GroupCount(5), RandomGeneratorFactory.of("L64X128MixRandom").create(seed));

            Draw dealt = UnitDeal.deal(roster, new GroupCount(5), SplitMode.KEEP_COUPLES,
                    RandomGeneratorFactory.of("L64X128MixRandom").create(seed));

            assertThat(dealt.groups()).isEqualTo(original.groups());
            assertThat(dealt.unevenSizes()).isFalse();
        }
    }

    @Test
    void withoutCouplesTheCoupleKeepingDealKeepsEveryMemberUniformAcrossGroups() {
        RandomGenerator random = seeded();
        List<GroupMember> roster = roster(12);
        int draws = 100_000;
        int[][] hits = new int[12][4];
        for (int draw = 0; draw < draws; draw++) {
            for (Group group : UnitDeal.deal(roster, new GroupCount(4), SplitMode.KEEP_COUPLES, random).groups()) {
                for (GroupMember member : group.members()) {
                    hits[roster.indexOf(member)][group.number() - 1]++;
                }
            }
        }

        double expected = draws / 4.0;
        for (int member = 0; member < 12; member++) {
            for (int group = 0; group < 4; group++) {
                assertThat((double) hits[member][group]).isCloseTo(expected, within(expected * TOLERANCE));
            }
        }
    }
}
