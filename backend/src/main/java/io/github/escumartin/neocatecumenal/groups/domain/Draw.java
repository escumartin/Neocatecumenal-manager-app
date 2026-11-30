package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

public record Draw(List<Group> groups) {

    public Draw {
        groups = List.copyOf(groups);
        if (groups.isEmpty() || !numberedFromOneWithoutGaps(groups) || !balanced(groups)) {
            throw new GroupsDomainException("INVALID_DRAW");
        }
    }

    private static boolean numberedFromOneWithoutGaps(List<Group> groups) {
        return IntStream.range(0, groups.size()).allMatch(index -> groups.get(index).number() == index + 1);
    }

    private static boolean balanced(List<Group> groups) {
        IntSummaryStatistics sizes = groups.stream().mapToInt(group -> group.members().size()).summaryStatistics();
        return sizes.getMax() - sizes.getMin() <= 1;
    }

    public static Draw of(List<GroupMember> roster, GroupCount count, RandomGenerator random) {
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

    private static <T> List<T> shuffled(List<T> items, RandomGenerator random) {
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
