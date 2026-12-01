package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import org.junit.jupiter.api.Test;

class CompanionSearchTest {

    private static final long ITERATIONS = SearchCalibration.ITERATIONS;
    private static final int SEEDS = 100;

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

    private static final class Campaign {

        private final List<GroupMember> roster;
        private final GroupCount groups;
        private final RandomGenerator random;
        private final long iterations;
        private final List<UsedDraw> used = new ArrayList<>();
        private final Set<Set<MemberRef>> met = new HashSet<>();
        private int repeatedPairs;

        Campaign(List<GroupMember> roster, int groups, long seed, long iterations) {
            this.roster = roster;
            this.groups = new GroupCount(groups);
            this.random = seeded(seed);
            this.iterations = iterations;
        }

        Draw next() {
            CompanionHistory history = CompanionHistory.replay(used, roster);
            SearchOutcome outcome = CompanionSearch.search(roster, groups, SplitMode.KEEP_COUPLES, history,
                    SearchBudget.iterations(iterations), random);
            int roundRepeats = 0;
            for (Group group : outcome.best().groups()) {
                for (GroupMember first : group.members()) {
                    for (GroupMember second : group.members()) {
                        boolean spouses = first.spouse().filter(second.id()::equals).isPresent();
                        if (first.id().value().compareTo(second.id().value()) < 0 && !spouses
                                && !met.add(Set.of(first.id(), second.id()))) {
                            roundRepeats++;
                        }
                    }
                }
            }
            assertThat(outcome.bestCost().repeats()).isEqualTo(roundRepeats);
            repeatedPairs += roundRepeats;
            used.add(used(outcome.best(), used.size() + 1));
            Set<UUID> purged = HistoryRetention.toPurge(used, roster);
            used.removeIf(draw -> purged.contains(draw.id()));
            return outcome.best();
        }

        int repeatedPairs() {
            return repeatedPairs;
        }
    }

    private static int seedsWithAtMost(int limit, List<GroupMember> roster, int groups, int rounds) {
        int accepted = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            Campaign campaign = new Campaign(roster, groups, seed, ITERATIONS);
            for (int round = 0; round < rounds; round++) {
                campaign.next();
            }
            if (campaign.repeatedPairs() <= limit) {
                accepted++;
            }
        }
        return accepted;
    }

    @Test
    void nineMembersInThreeGroupsMeetEveryPairExactlyOnceInFourDrawsInEverySeed() {
        List<GroupMember> roster = roster(0, 9);

        assertThat(seedsWithAtMost(0, roster, 3, 4)).isEqualTo(SEEDS);
    }

    @Test
    void twentyFourMembersInSixGroupsRepeatAtMostTwoPairsInFiveDrawsInNinetyFivePercentOfSeeds() {
        List<GroupMember> roster = roster(0, 24);

        assertThat(seedsWithAtMost(2, roster, 6, 5)).isGreaterThanOrEqualTo(95);
    }

    @Test
    void tenCouplesAndTenSinglesInFiveGroupsKeepTheShapeAndRepeatAtMostFourPairsInNinetyFivePercentOfSeeds() {
        List<GroupMember> roster = roster(10, 10);
        int accepted = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            Campaign campaign = new Campaign(roster, 5, seed, ITERATIONS);
            for (int round = 0; round < 4; round++) {
                Draw draw = campaign.next();
                draw.groups().forEach(group -> {
                    long couples = Unit.fromRoster(group.members()).stream().filter(Unit.Couple.class::isInstance)
                            .count();
                    assertThat(couples).isEqualTo(2);
                    assertThat(group.members()).hasSize(6);
                });
            }
            if (campaign.repeatedPairs() <= 4) {
                accepted++;
            }
        }

        assertThat(accepted).isGreaterThanOrEqualTo(95);
    }

    @Test
    void theBestDrawNeverCostsMoreThanTheConstructionAndOnAverageCostsLess() {
        long bestRepeats = 0;
        long baselineRepeats = 0;
        for (long seed = 0; seed < 1000; seed++) {
            RandomGenerator random = seeded(seed);
            int couples = random.nextInt(5);
            List<GroupMember> roster = roster(couples, 4 + random.nextInt(10));
            GroupCount groups = new GroupCount(2 + random.nextInt(4));
            List<UsedDraw> draws = new ArrayList<>();
            int drawCount = 2 + random.nextInt(7);
            for (int order = 1; order <= drawCount; order++) {
                draws.add(used(UnitDeal.deal(roster, groups, SplitMode.KEEP_COUPLES, random), order));
            }
            CompanionHistory history = CompanionHistory.replay(draws, roster);

            SearchOutcome outcome = CompanionSearch.search(roster, groups, SplitMode.KEEP_COUPLES, history,
                    SearchBudget.iterations(1_500), random);

            assertThat(outcome.bestCost()).isLessThanOrEqualTo(outcome.baselineCost());
            bestRepeats += outcome.bestCost().repeats();
            baselineRepeats += outcome.baselineCost().repeats();
        }

        assertThat(bestRepeats).isLessThan(baselineRepeats);
    }

    @Test
    void withoutAnyWeightTheResultIsTheConstructionAndNothingIsSearched() {
        List<GroupMember> roster = roster(3, 6);
        CompanionHistory empty = CompanionHistory.replay(List.of(), roster);

        SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(4), SplitMode.KEEP_COUPLES, empty,
                SearchBudget.iterations(ITERATIONS), seeded(7));

        assertThat(outcome.best()).isEqualTo(UnitDeal.deal(roster, new GroupCount(4), SplitMode.KEEP_COUPLES,
                seeded(7)));
        assertThat(outcome.bestCost()).isEqualTo(new DrawCost(0, 0));
        assertThat(outcome.baselineCost()).isEqualTo(new DrawCost(0, 0));
    }

    private static List<GroupMember> hardRoster() {
        return roster(0, 3);
    }

    private static CompanionHistory everyPairCostsSomething(List<GroupMember> roster) {
        GroupMember a = roster.get(0);
        GroupMember b = roster.get(1);
        GroupMember c = roster.get(2);
        List<UsedDraw> draws = List.of(
                UsedDraws.number(1, List.of(a, b), List.of(c)),
                UsedDraws.number(2, List.of(a, c), List.of(b)),
                UsedDraws.number(3, List.of(b, c), List.of(a)));
        return CompanionHistory.replay(draws, roster);
    }

    @Test
    void whenNoDrawCostsNothingTheSearchEndsByIterations() {
        List<GroupMember> roster = hardRoster();
        CompanionHistory history = everyPairCostsSomething(roster);

        SearchOutcome outcome = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> CompanionSearch.search(
                roster, new GroupCount(2), SplitMode.KEEP_COUPLES, history, SearchBudget.iterations(500), seeded(3)));

        assertThat(outcome.bestCost()).isEqualTo(new DrawCost(0, 1));
        assertThat(outcome.bestCost()).isLessThanOrEqualTo(outcome.baselineCost());
    }

    @Test
    void whenNoDrawCostsNothingTheSearchEndsByTime() {
        List<GroupMember> roster = hardRoster();
        CompanionHistory history = everyPairCostsSomething(roster);
        AtomicLong clock = new AtomicLong();
        SearchBudget budget = new SearchBudget(Duration.ofMillis(10), Long.MAX_VALUE,
                () -> clock.addAndGet(1_000_000));

        SearchOutcome outcome = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> CompanionSearch.search(
                roster, new GroupCount(2), SplitMode.KEEP_COUPLES, history, budget, seeded(3)));

        assertThat(outcome.bestCost()).isLessThanOrEqualTo(outcome.baselineCost());
    }

    @Test
    void aZeroCostDrawEndsTheSearchEvenWithAnEndlessBudget() {
        List<GroupMember> roster = roster(0, 6);
        CompanionHistory history = CompanionHistory.replay(
                List.of(UsedDraws.number(1, roster.subList(0, 2), roster.subList(2, 4), roster.subList(4, 6))), roster);
        SearchBudget endless = new SearchBudget(Duration.ofDays(1), Long.MAX_VALUE, () -> 0L);

        SearchOutcome outcome = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> CompanionSearch.search(
                roster, new GroupCount(3), SplitMode.KEEP_COUPLES, history, endless, seeded(5)));

        assertThat(outcome.bestCost()).isEqualTo(new DrawCost(0, 0));
        assertThat(history.costOf(outcome.best())).isEqualTo(new DrawCost(0, 0));
    }

    @Test
    void amongEquallyGoodDrawsTheChoiceIsRandom() {
        List<GroupMember> roster = roster(0, 4);
        GroupMember a = roster.get(0);
        CompanionHistory history = CompanionHistory.replay(
                List.of(UsedDraws.number(1, List.of(a, roster.get(1)), List.of(roster.get(2), roster.get(3)))),
                roster);
        Set<MemberRef> companionsOfA = new HashSet<>();

        for (long seed = 1; seed <= 200; seed++) {
            Draw best = CompanionSearch.search(roster, new GroupCount(2), SplitMode.KEEP_COUPLES, history,
                    SearchBudget.iterations(ITERATIONS), seeded(seed)).best();
            best.groups().stream().filter(group -> group.members().contains(a)).findFirst().orElseThrow().members()
                    .stream().filter(member -> !member.equals(a)).forEach(member -> companionsOfA.add(member.id()));
        }

        assertThat(companionsOfA).containsExactlyInAnyOrder(roster.get(2).id(), roster.get(3).id());
    }

    @Test
    void everyResultKeepsTheHardRulesAndTheReportedCostIsTheRealOne() {
        List<GroupMember> roster = roster(4, 5);
        for (long seed = 1; seed <= 200; seed++) {
            RandomGenerator random = seeded(seed);
            List<UsedDraw> draws = new ArrayList<>();
            for (int order = 1; order <= 4; order++) {
                draws.add(used(UnitDeal.deal(roster, new GroupCount(3), SplitMode.KEEP_COUPLES, random), order));
            }
            CompanionHistory history = CompanionHistory.replay(draws, roster);

            SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(3), SplitMode.KEEP_COUPLES,
                    history, SearchBudget.iterations(2_000), random);

            Draw best = outcome.best();
            assertThat(best.groups().stream().flatMap(group -> group.members().stream()).toList())
                    .containsExactlyInAnyOrderElementsOf(roster);
            best.groups().forEach(group -> {
                for (GroupMember member : group.members()) {
                    member.spouse().ifPresent(spouse -> assertThat(group.members()).extracting(GroupMember::id)
                            .contains(spouse));
                }
            });
            List<Long> couplesPerGroup = best.groups().stream().map(group -> Unit.fromRoster(group.members())
                    .stream().filter(Unit.Couple.class::isInstance).count()).toList();
            assertThat(couplesPerGroup.stream().mapToLong(Long::longValue).max().orElseThrow()
                    - couplesPerGroup.stream().mapToLong(Long::longValue).min().orElseThrow()).isLessThanOrEqualTo(1);
            assertThat(history.costOf(best)).isEqualTo(outcome.bestCost());
        }
    }

    @Test
    void aCommunityWithoutCouplesIsSearchedTheSameInEitherMode() {
        List<GroupMember> roster = roster(0, 6);
        CompanionHistory history = CompanionHistory.replay(
                List.of(UsedDraws.number(1, roster.subList(0, 2), roster.subList(2, 4), roster.subList(4, 6))), roster);

        SearchOutcome outcome = CompanionSearch.search(roster, new GroupCount(3), SplitMode.SEPARATE_COUPLES, history,
                SearchBudget.iterations(ITERATIONS), seeded(9));

        assertThat(outcome.bestCost()).isEqualTo(new DrawCost(0, 0));
    }
}
