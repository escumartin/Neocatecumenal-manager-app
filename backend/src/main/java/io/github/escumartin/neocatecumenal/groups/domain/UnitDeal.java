package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

public final class UnitDeal {

    private UnitDeal() {
    }

    public static Draw deal(List<GroupMember> roster, GroupCount count, SplitMode mode, RandomGenerator random) {
        List<Unit> units = Unit.fromRoster(roster);
        boolean hasCouples = units.stream().anyMatch(Unit.Couple.class::isInstance);
        if (!hasCouples) {
            return Draw.of(roster, count, random);
        }
        if (mode == SplitMode.SEPARATE_COUPLES) {
            return separatingCouples(roster, units, count, random);
        }
        return keepingCouples(roster, units, count, random);
    }

    private static Draw separatingCouples(List<GroupMember> roster, List<Unit> units, GroupCount count,
            RandomGenerator random) {
        int groupCount = count.value();
        List<Integer> turnOrder = Draw.shuffled(IntStream.rangeClosed(1, groupCount).boxed().toList(), random);
        List<Unit> couples = Draw.shuffled(units.stream().filter(Unit.Couple.class::isInstance).toList(), random);
        List<Unit> singles = Draw.shuffled(units.stream().filter(Unit.Single.class::isInstance).toList(), random);
        List<List<Unit>> unitsByGroup = new ArrayList<>();
        int[] people = new int[groupCount];
        for (int index = 0; index < groupCount; index++) {
            unitsByGroup.add(new ArrayList<>());
        }
        int position = 0;
        for (Unit couple : couples) {
            for (GroupMember spouse : couple.members()) {
                int group = turnOrder.get(position++ % groupCount) - 1;
                unitsByGroup.get(group).add(new Unit.Single(spouse));
                people[group]++;
            }
        }
        for (Unit single : singles) {
            int group = smallestGroup(people, turnOrder);
            unitsByGroup.get(group).add(single);
            people[group]++;
        }
        return assemble(roster, unitsByGroup, SplitMode.SEPARATE_COUPLES);
    }

    private static Draw keepingCouples(List<GroupMember> roster, List<Unit> units, GroupCount count,
            RandomGenerator random) {
        int groupCount = count.value();
        List<Integer> turnOrder = Draw.shuffled(IntStream.rangeClosed(1, groupCount).boxed().toList(), random);
        List<Unit> couples = Draw.shuffled(units.stream().filter(Unit.Couple.class::isInstance).toList(), random);
        List<Unit> singles = Draw.shuffled(units.stream().filter(Unit.Single.class::isInstance).toList(), random);
        List<List<Unit>> unitsByGroup = new ArrayList<>();
        int[] people = new int[groupCount];
        for (int index = 0; index < groupCount; index++) {
            unitsByGroup.add(new ArrayList<>());
        }
        for (int position = 0; position < couples.size(); position++) {
            int group = turnOrder.get(position % groupCount) - 1;
            unitsByGroup.get(group).add(couples.get(position));
            people[group] += 2;
        }
        for (Unit single : singles) {
            int group = smallestGroup(people, turnOrder);
            unitsByGroup.get(group).add(single);
            people[group]++;
        }
        return assemble(roster, unitsByGroup, SplitMode.KEEP_COUPLES);
    }

    static Draw assemble(List<GroupMember> roster, List<List<Unit>> unitsByGroup, SplitMode mode) {
        Map<MemberRef, Integer> rosterPosition = new HashMap<>();
        for (int index = 0; index < roster.size(); index++) {
            rosterPosition.put(roster.get(index).id(), index);
        }
        List<Group> groups = new ArrayList<>();
        for (int index = 0; index < unitsByGroup.size(); index++) {
            List<GroupMember> members = unitsByGroup.get(index).stream()
                    .sorted(Comparator.comparingInt(unit -> firstPosition(unit, rosterPosition)))
                    .flatMap(unit -> inRosterOrder(unit, rosterPosition).stream()).toList();
            groups.add(new Group(index + 1, members));
        }
        return mode == SplitMode.KEEP_COUPLES ? new Draw(groups) : new Draw(groups, mode, false);
    }

    private static int smallestGroup(int[] people, List<Integer> turnOrder) {
        int best = turnOrder.get(0) - 1;
        for (int number : turnOrder) {
            if (people[number - 1] < people[best]) {
                best = number - 1;
            }
        }
        return best;
    }

    private static int firstPosition(Unit unit, Map<MemberRef, Integer> rosterPosition) {
        return unit.members().stream().mapToInt(member -> rosterPosition.get(member.id())).min().orElseThrow();
    }

    private static List<GroupMember> inRosterOrder(Unit unit, Map<MemberRef, Integer> rosterPosition) {
        return unit.members().stream().sorted(Comparator.comparingInt(member -> rosterPosition.get(member.id())))
                .toList();
    }
}
