package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

public final class CompanionSearch {

    private static final int RESTART_AFTER = 1_500;
    private static final int TIME_CHECK_MASK = 255;
    private static final DrawCost NO_COST = new DrawCost(0, 0);

    private CompanionSearch() {
    }

    public static SearchOutcome search(List<GroupMember> roster, GroupCount count, SplitMode mode,
            CompanionHistory history, SearchBudget budget, RandomGenerator random) {
        Draw baseline = UnitDeal.deal(roster, count, mode, random);
        DrawCost baselineCost = history.costOf(baseline);
        if (!history.hasWeights() || baselineCost.equals(NO_COST) || Unit.fromRoster(roster).size() < 2) {
            return new SearchOutcome(baseline, baselineCost, baselineCost);
        }
        Draw best = new Search(roster, count, mode, history, budget, random).run(baseline);
        return new SearchOutcome(best, history.costOf(best), baselineCost);
    }

    private static final class Search {

        private final List<GroupMember> roster;
        private final GroupCount count;
        private final SplitMode mode;
        private final CompanionHistory history;
        private final SearchBudget budget;
        private final RandomGenerator random;
        private final List<Unit> units;
        private final int[][] unitPersons;
        private final boolean[] single;
        private final boolean hasCouples;
        private final int[] spouseOf;
        private final GroupMember[] memberOfPerson;
        private final int[] groupOfPerson;
        private final int[][] membersOfGroup;
        private final int[] groupSize;
        private final int[] positionInGroup;
        private final int[] couplesInGroup;
        private final int[] bestGroupOfPerson;
        private long cost;
        private long bestCost = Long.MAX_VALUE;
        private long equalBest;

        Search(List<GroupMember> roster, GroupCount count, SplitMode mode, CompanionHistory history,
                SearchBudget budget, RandomGenerator random) {
            this.roster = roster;
            this.count = count;
            this.mode = mode;
            this.history = history;
            this.budget = budget;
            this.random = random;
            this.units = Unit.fromRoster(roster);
            this.unitPersons = units.stream().map(unit -> unit.members().stream()
                    .mapToInt(member -> history.indexOf(member.id())).toArray()).toArray(int[][]::new);
            this.single = new boolean[roster.size()];
            this.hasCouples = units.stream().anyMatch(Unit.Couple.class::isInstance);
            IntStream.range(0, units.size()).filter(unit -> unitPersons[unit].length == 1)
                    .forEach(unit -> single[unitPersons[unit][0]] = true);
            this.spouseOf = new int[roster.size()];
            Arrays.fill(spouseOf, -1);
            Arrays.stream(unitPersons).filter(persons -> persons.length == 2).forEach(persons -> {
                spouseOf[persons[0]] = persons[1];
                spouseOf[persons[1]] = persons[0];
            });
            this.memberOfPerson = new GroupMember[roster.size()];
            roster.forEach(member -> memberOfPerson[history.indexOf(member.id())] = member);
            this.groupOfPerson = new int[roster.size()];
            this.membersOfGroup = new int[count.value()][roster.size()];
            this.groupSize = new int[count.value()];
            this.positionInGroup = new int[roster.size()];
            this.couplesInGroup = new int[count.value()];
            this.bestGroupOfPerson = new int[roster.size()];
        }

        Draw run(Draw baseline) {
            load(baseline);
            record();
            long runBest = cost;
            long stagnation = 0;
            long start = budget.nanoTime().getAsLong();
            for (long iteration = 0; iteration < budget.maxIterations() && bestCost > 0; iteration++) {
                if ((iteration & TIME_CHECK_MASK) == 0 && budget.timeSpent(start, budget.nanoTime().getAsLong())) {
                    break;
                }
                if (tryMove()) {
                    record();
                }
                if (cost < runBest) {
                    runBest = cost;
                    stagnation = 0;
                } else if (++stagnation >= RESTART_AFTER) {
                    load(UnitDeal.deal(roster, count, mode, random));
                    record();
                    runBest = cost;
                    stagnation = 0;
                }
            }
            return bestDraw();
        }

        private boolean tryMove() {
            if (mode == SplitMode.KEEP_COUPLES || !hasCouples) {
                return keepCouplesMove();
            }
            return separateCouplesMove();
        }

        private boolean separateCouplesMove() {
            int first = random.nextInt(spouseOf.length);
            int second = random.nextInt(spouseOf.length);
            int firstGroup = groupOfPerson[first];
            int secondGroup = groupOfPerson[second];
            if (firstGroup == secondGroup) {
                return false;
            }
            boolean firstMarried = spouseOf[first] >= 0;
            boolean secondMarried = spouseOf[second] >= 0;
            if (firstMarried && spouseOf[first] != second && groupOfPerson[spouseOf[first]] == secondGroup
                    || secondMarried && spouseOf[second] != first && groupOfPerson[spouseOf[second]] == firstGroup) {
                return false;
            }
            if (firstMarried == secondMarried) {
                return swap(new int[] {first}, new int[] {second}, firstGroup, secondGroup, false);
            }
            int married = firstMarried ? first : second;
            int single = firstMarried ? second : first;
            int marriedGroup = groupOfPerson[married];
            int singleGroup = groupOfPerson[single];
            if (!couplesStayBalanced(marriedGroup, singleGroup)) {
                return false;
            }
            return swap(new int[] {married}, new int[] {single}, marriedGroup, singleGroup, true);
        }

        private boolean keepCouplesMove() {
            int[] first = unitPersons[random.nextInt(unitPersons.length)];
            int[] second = unitPersons[random.nextInt(unitPersons.length)];
            int firstGroup = groupOfPerson[first[0]];
            int secondGroup = groupOfPerson[second[0]];
            if (firstGroup == secondGroup) {
                return false;
            }
            if (first.length == second.length) {
                return swap(first, second, firstGroup, secondGroup, false);
            }
            int[] couple = first.length == 2 ? first : second;
            int[] lone = first.length == 2 ? second : first;
            int coupleGroup = groupOfPerson[couple[0]];
            int loneGroup = groupOfPerson[lone[0]];
            int companion = anotherSingleIn(loneGroup, lone[0]);
            if (companion < 0 || !couplesStayBalanced(coupleGroup, loneGroup)) {
                return false;
            }
            return swap(couple, new int[] {lone[0], companion}, coupleGroup, loneGroup, true);
        }

        private int anotherSingleIn(int group, int except) {
            int size = groupSize[group];
            int offset = random.nextInt(size);
            for (int step = 0; step < size; step++) {
                int person = membersOfGroup[group][(offset + step) % size];
                if (person != except && single[person]) {
                    return person;
                }
            }
            return -1;
        }

        private boolean couplesStayBalanced(int coupleGroup, int loneGroup) {
            couplesInGroup[coupleGroup]--;
            couplesInGroup[loneGroup]++;
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int number : couplesInGroup) {
                min = Math.min(min, number);
                max = Math.max(max, number);
            }
            couplesInGroup[coupleGroup]++;
            couplesInGroup[loneGroup]--;
            return max - min <= 1;
        }

        private boolean swap(int[] leaving, int[] entering, int leavingGroup, int enteringGroup,
                boolean movesCouple) {
            long delta = contribution(entering, leaving, leavingGroup) - contribution(leaving, leaving, leavingGroup)
                    + contribution(leaving, entering, enteringGroup) - contribution(entering, entering, enteringGroup);
            if (delta > 0) {
                return false;
            }
            for (int index = 0; index < leaving.length; index++) {
                int out = leaving[index];
                int in = entering[index];
                int outPosition = positionInGroup[out];
                int inPosition = positionInGroup[in];
                membersOfGroup[leavingGroup][outPosition] = in;
                positionInGroup[in] = outPosition;
                membersOfGroup[enteringGroup][inPosition] = out;
                positionInGroup[out] = inPosition;
                groupOfPerson[out] = enteringGroup;
                groupOfPerson[in] = leavingGroup;
            }
            if (movesCouple) {
                couplesInGroup[leavingGroup]--;
                couplesInGroup[enteringGroup]++;
            }
            cost += delta;
            return true;
        }

        private long contribution(int[] persons, int[] departing, int group) {
            long sum = 0;
            int[] members = membersOfGroup[group];
            for (int person : persons) {
                for (int index = 0; index < groupSize[group]; index++) {
                    int other = members[index];
                    if (!isDeparting(other, departing)) {
                        sum += history.weight(person, other);
                    }
                }
            }
            return sum;
        }

        private static boolean isDeparting(int person, int[] departing) {
            for (int leaving : departing) {
                if (leaving == person) {
                    return true;
                }
            }
            return false;
        }

        private void load(Draw draw) {
            Arrays.fill(groupSize, 0);
            Arrays.fill(couplesInGroup, 0);
            for (Group group : draw.groups()) {
                int index = group.number() - 1;
                for (GroupMember member : group.members()) {
                    int person = history.indexOf(member.id());
                    groupOfPerson[person] = index;
                    positionInGroup[person] = groupSize[index];
                    membersOfGroup[index][groupSize[index]++] = person;
                }
            }
            if (mode == SplitMode.SEPARATE_COUPLES) {
                IntStream.range(0, spouseOf.length).filter(person -> spouseOf[person] >= 0)
                        .forEach(person -> couplesInGroup[groupOfPerson[person]]++);
            } else {
                Arrays.stream(unitPersons).filter(persons -> persons.length == 2)
                        .forEach(persons -> couplesInGroup[groupOfPerson[persons[0]]]++);
            }
            cost = 0;
            for (int group = 0; group < groupSize.length; group++) {
                for (int first = 0; first < groupSize[group]; first++) {
                    for (int second = first + 1; second < groupSize[group]; second++) {
                        cost += history.weight(membersOfGroup[group][first], membersOfGroup[group][second]);
                    }
                }
            }
        }

        private void record() {
            if (cost < bestCost) {
                bestCost = cost;
                equalBest = 1;
                System.arraycopy(groupOfPerson, 0, bestGroupOfPerson, 0, groupOfPerson.length);
            } else if (cost == bestCost && random.nextLong(++equalBest) == 0) {
                System.arraycopy(groupOfPerson, 0, bestGroupOfPerson, 0, groupOfPerson.length);
            }
        }

        private Draw bestDraw() {
            List<List<Unit>> unitsByGroup = new ArrayList<>();
            for (int group = 0; group < count.value(); group++) {
                unitsByGroup.add(new ArrayList<>());
            }
            if (mode == SplitMode.SEPARATE_COUPLES && hasCouples) {
                for (int person = 0; person < memberOfPerson.length; person++) {
                    unitsByGroup.get(bestGroupOfPerson[person]).add(new Unit.Single(memberOfPerson[person]));
                }
                return UnitDeal.assemble(roster, unitsByGroup, SplitMode.SEPARATE_COUPLES);
            }
            for (int unit = 0; unit < units.size(); unit++) {
                unitsByGroup.get(bestGroupOfPerson[unitPersons[unit][0]]).add(units.get(unit));
            }
            return UnitDeal.assemble(roster, unitsByGroup, SplitMode.KEEP_COUPLES);
        }
    }
}
