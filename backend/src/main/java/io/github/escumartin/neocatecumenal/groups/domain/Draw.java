package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

public record Draw(List<Group> groups, SplitMode mode, boolean unevenSizes) {

    public Draw {
        groups = List.copyOf(groups);
        Objects.requireNonNull(mode);
        if (groups.isEmpty() || !numberedFromOneWithoutGaps(groups) || !respectsMode(groups, mode, unevenSizes)) {
            throw new GroupsDomainException("INVALID_DRAW");
        }
    }

    public Draw(List<Group> groups) {
        this(groups, SplitMode.KEEP_COUPLES, sizeSpread(groups) == 2);
    }

    private static boolean numberedFromOneWithoutGaps(List<Group> groups) {
        return IntStream.range(0, groups.size()).allMatch(index -> groups.get(index).number() == index + 1);
    }

    private static boolean respectsMode(List<Group> groups, SplitMode mode, boolean unevenSizes) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        groups.forEach(group -> group.members().forEach(member -> groupOf.put(member.id(), group.number())));
        List<Unit.Couple> couples = Unit.fromRoster(groups.stream().flatMap(group -> group.members().stream()).toList())
                .stream().filter(Unit.Couple.class::isInstance).map(Unit.Couple.class::cast).toList();
        int spread = sizeSpread(groups);
        return switch (mode) {
            case KEEP_COUPLES -> unevenSizes == (spread == 2)
                    && spread <= (couples.isEmpty() ? 1 : 2)
                    && couples.stream().allMatch(couple -> sameGroup(couple, groupOf))
                    && spreadOfCountsPerGroup(groups, couples.stream().map(couple -> groupOf.get(couple.first().id()))
                            .toList()) <= 1;
            case SEPARATE_COUPLES -> !unevenSizes
                    && spread <= 1
                    && couples.stream().noneMatch(couple -> sameGroup(couple, groupOf))
                    && spreadOfCountsPerGroup(groups, couples.stream().flatMap(couple -> couple.members().stream())
                            .map(member -> groupOf.get(member.id())).toList()) <= 1;
        };
    }

    private static boolean sameGroup(Unit.Couple couple, Map<MemberRef, Integer> groupOf) {
        return groupOf.get(couple.first().id()).equals(groupOf.get(couple.second().id()));
    }

    private static int spreadOfCountsPerGroup(List<Group> groups, List<Integer> groupNumbers) {
        int[] counts = new int[groups.size()];
        groupNumbers.forEach(number -> counts[number - 1]++);
        IntSummaryStatistics statistics = IntStream.of(counts).summaryStatistics();
        return statistics.getMax() - statistics.getMin();
    }

    private static int sizeSpread(List<Group> groups) {
        IntSummaryStatistics sizes = groups.stream().mapToInt(group -> group.members().size()).summaryStatistics();
        return groups.isEmpty() ? 0 : sizes.getMax() - sizes.getMin();
    }

    static Draw of(List<GroupMember> roster, GroupCount count, RandomGenerator random) {
        int groupCount = count.value();
        List<Integer> memberOrder = shuffled(IntStream.range(0, roster.size()).boxed().toList(), random);
        List<Integer> groupNumbers = shuffled(IntStream.rangeClosed(1, groupCount).boxed().toList(), random);
        List<List<Integer>> positionsByGroup = new ArrayList<>();
        for (int index = 0; index < groupCount; index++) {
            positionsByGroup.add(new ArrayList<>());
        }
        for (int position = 0; position < memberOrder.size(); position++) {
            int number = groupNumbers.get(position % groupCount);
            positionsByGroup.get(number - 1).add(memberOrder.get(position));
        }
        List<Group> groups = new ArrayList<>();
        for (int index = 0; index < groupCount; index++) {
            List<GroupMember> members = positionsByGroup.get(index).stream().sorted().map(roster::get).toList();
            groups.add(new Group(index + 1, members));
        }
        return new Draw(groups);
    }

    static <T> List<T> shuffled(List<T> items, RandomGenerator random) {
        List<T> copy = new ArrayList<>(items);
        for (int index = copy.size() - 1; index > 0; index--) {
            int other = random.nextInt(index + 1);
            T swap = copy.get(index);
            copy.set(index, copy.get(other));
            copy.set(other, swap);
        }
        return copy;
    }
}
