package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import org.junit.jupiter.api.Test;

class CompanionSearchSeparateTest {

    private static final long ITERATIONS = SearchCalibration.ITERATIONS;

    private static RandomGenerator seeded(long seed) {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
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

    private static UsedDraw used(Draw draw, int order) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        draw.groups().forEach(group -> group.members().forEach(member -> groupOf.put(member.id(), group.number())));
        return UsedDraws.of(UUID.randomUUID(), UsedDraws.COMMUNITY, UsedDraws.START.plusSeconds(order), groupOf,
                draw.groups().size());
    }

    private static int spread(List<Long> values) {
        return (int) (values.stream().mapToLong(Long::longValue).max().orElse(0)
                - values.stream().mapToLong(Long::longValue).min().orElse(0));
    }

    private static void assertSeparated(Draw draw, List<GroupMember> roster) {
        assertThat(draw.groups().stream().flatMap(group -> group.members().stream()).toList())
                .containsExactlyInAnyOrderElementsOf(roster);
        draw.groups().forEach(group -> group.members().forEach(member -> member.spouse().ifPresent(spouse ->
                assertThat(group.members()).extracting(GroupMember::id).doesNotContain(spouse))));
        assertThat(spread(draw.groups().stream().map(group -> (long) group.members().size()).toList()))
                .isLessThanOrEqualTo(1);
        assertThat(spread(draw.groups().stream().map(group -> group.members().stream()
                .filter(member -> member.spouse().isPresent()).count()).toList())).isLessThanOrEqualTo(1);
        assertThat(draw.mode()).isEqualTo(SplitMode.SEPARATE_COUPLES);
        assertThat(draw.unevenSizes()).isFalse();
    }

    @Test
    void everyResultAcrossManySeedsKeepsTheSpousesApartAndTheGroupsBalanced() {
        List<GroupMember> roster = roster(4, 5);
        for (long seed = 1; seed <= 200; seed++) {
            RandomGenerator random = seeded(seed);
            List<UsedDraw> draws = new ArrayList<>();
            for (int order = 1; order <= 4; order++) {
                draws.add(used(UnitDeal.deal(roster, new GroupCount(3), SplitMode.SEPARATE_COUPLES, random), order));
            }
            CompanionHistory history = CompanionHistory.replay(draws, roster);

            SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(3), SplitMode.SEPARATE_COUPLES,
                    history, SearchBudget.iterations(2_000), random);

            assertSeparated(outcome.best(), roster);
            assertThat(history.costOf(outcome.best())).isEqualTo(outcome.bestCost());
        }
    }

    @Test
    void marriedPeopleSwappedForSinglesNeverFallWithTheirSpouseNorBreakTheMarriedBalance() {
        List<GroupMember> roster = roster(3, 3);
        for (long seed = 1; seed <= 200; seed++) {
            RandomGenerator random = seeded(seed);
            List<UsedDraw> draws = new ArrayList<>();
            for (int order = 1; order <= 3; order++) {
                draws.add(used(UnitDeal.deal(roster, new GroupCount(4), SplitMode.SEPARATE_COUPLES, random), order));
            }
            CompanionHistory history = CompanionHistory.replay(draws, roster);

            SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(4), SplitMode.SEPARATE_COUPLES,
                    history, SearchBudget.iterations(ITERATIONS), random);

            assertSeparated(outcome.best(), roster);
        }
    }

    @Test
    void theBestDrawNeverCostsMoreThanTheConstructionAndOnAverageCostsLess() {
        long bestRepeats = 0;
        long baselineRepeats = 0;
        for (long seed = 0; seed < 500; seed++) {
            RandomGenerator random = seeded(seed);
            List<GroupMember> roster = roster(1 + random.nextInt(5), 3 + random.nextInt(10));
            GroupCount groups = new GroupCount(2 + random.nextInt(4));
            List<UsedDraw> draws = new ArrayList<>();
            int drawCount = 2 + random.nextInt(6);
            for (int order = 1; order <= drawCount; order++) {
                draws.add(used(UnitDeal.deal(roster, groups, SplitMode.SEPARATE_COUPLES, random), order));
            }
            CompanionHistory history = CompanionHistory.replay(draws, roster);

            SearchOutcome outcome = CompanionSearch.search(roster, groups, SplitMode.SEPARATE_COUPLES, history,
                    SearchBudget.iterations(1_500), random);

            assertThat(outcome.bestCost()).isLessThanOrEqualTo(outcome.baselineCost());
            assertSeparated(outcome.best(), roster);
            bestRepeats += outcome.bestCost().repeats();
            baselineRepeats += outcome.baselineCost().repeats();
        }

        assertThat(bestRepeats).isLessThan(baselineRepeats);
    }

    @Test
    void theHistoryIsAppliedOnceTheSpousesAreSeparated() {
        List<GroupMember> roster = roster(2, 0);
        GroupMember firstWife = roster.get(0);
        GroupMember firstHusband = roster.get(1);
        GroupMember secondWife = roster.get(2);
        GroupMember secondHusband = roster.get(3);
        CompanionHistory history = CompanionHistory.replay(List.of(
                UsedDraws.number(1, List.of(firstWife, secondWife), List.of(firstHusband, secondHusband))), roster);

        for (long seed = 1; seed <= 100; seed++) {
            SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(2), SplitMode.SEPARATE_COUPLES,
                    history, SearchBudget.iterations(ITERATIONS), seeded(seed));

            assertThat(outcome.bestCost()).isEqualTo(new DrawCost(0, 0));
            assertSeparated(outcome.best(), roster);
        }
    }
}
