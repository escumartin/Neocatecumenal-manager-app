package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

public final class CompanionHistory {

    private static final int REPEAT_SHIFT = 32;
    private static final long RECENCY_MASK = (1L << REPEAT_SHIFT) - 1;
    private static final Comparator<UsedDraw> CHRONOLOGICAL = Comparator.comparing(UsedDraw::markedAt)
            .thenComparing(UsedDraw::id);

    private final List<UsedDraw> chronological;
    private final Map<MemberRef, Integer> indexOf;
    private final int[] cycleStart;
    private final long[][] weight;
    private final boolean hasWeights;

    private CompanionHistory(List<UsedDraw> chronological, Map<MemberRef, Integer> indexOf, int[] cycleStart,
            long[][] weight) {
        this.chronological = chronological;
        this.indexOf = indexOf;
        this.cycleStart = cycleStart;
        this.weight = weight;
        this.hasWeights = Arrays.stream(weight).anyMatch(row -> Arrays.stream(row).anyMatch(value -> value != 0));
    }

    public static CompanionHistory replay(List<UsedDraw> draws, List<GroupMember> roster) {
        List<UsedDraw> ordered = draws.stream().sorted(CHRONOLOGICAL).toList();
        int size = roster.size();
        Map<MemberRef, Integer> indexOf = new HashMap<>();
        for (int index = 0; index < size; index++) {
            indexOf.put(roster.get(index).id(), index);
        }
        int[] spouse = spouses(roster, indexOf);
        int[][] lastMeeting = new int[size][size];
        Arrays.stream(lastMeeting).forEach(row -> Arrays.fill(row, -1));
        boolean[][] met = new boolean[size][size];
        int[] metCount = new int[size];
        int[] cycleStart = new int[size];
        int[] required = IntStream.range(0, size).map(index -> size - 1 - (spouse[index] >= 0 ? 1 : 0)).toArray();
        for (int position = 0; position < ordered.size(); position++) {
            List<List<Integer>> groups = groupsOf(ordered.get(position), indexOf);
            for (List<Integer> group : groups) {
                for (int first : group) {
                    for (int second : group) {
                        if (first != second && second != spouse[first]) {
                            lastMeeting[first][second] = position;
                            if (!met[first][second]) {
                                met[first][second] = true;
                                metCount[first]++;
                            }
                        }
                    }
                }
            }
            for (List<Integer> group : groups) {
                for (int member : group) {
                    if (required[member] > 0 && metCount[member] == required[member]) {
                        cycleStart[member] = position + 1;
                        Arrays.fill(met[member], false);
                        metCount[member] = 0;
                    }
                }
            }
        }
        return new CompanionHistory(ordered, indexOf, cycleStart, weights(lastMeeting, cycleStart));
    }

    private static int[] spouses(List<GroupMember> roster, Map<MemberRef, Integer> indexOf) {
        int[] spouse = new int[roster.size()];
        Arrays.fill(spouse, -1);
        for (Unit unit : Unit.fromRoster(roster)) {
            if (unit instanceof Unit.Couple couple) {
                int first = indexOf.get(couple.first().id());
                int second = indexOf.get(couple.second().id());
                spouse[first] = second;
                spouse[second] = first;
            }
        }
        return spouse;
    }

    private static List<List<Integer>> groupsOf(UsedDraw draw, Map<MemberRef, Integer> indexOf) {
        Map<Integer, List<Integer>> byGroup = new HashMap<>();
        draw.groupOf().forEach((member, group) -> {
            Integer index = indexOf.get(member);
            if (index != null) {
                byGroup.computeIfAbsent(group, key -> new ArrayList<>()).add(index);
            }
        });
        return List.copyOf(byGroup.values());
    }

    private static long[][] weights(int[][] lastMeeting, int[] cycleStart) {
        int size = cycleStart.length;
        long[][] weight = new long[size][size];
        for (int first = 0; first < size; first++) {
            for (int second = first + 1; second < size; second++) {
                int last = lastMeeting[first][second];
                if (last >= 0) {
                    long repeated = last >= Math.min(cycleStart[first], cycleStart[second]) ? 1 : 0;
                    weight[first][second] = (repeated << REPEAT_SHIFT) | (last + 1);
                    weight[second][first] = weight[first][second];
                }
            }
        }
        return weight;
    }

    public boolean hasWeights() {
        return hasWeights;
    }

    public boolean repeated(MemberRef first, MemberRef second) {
        return (weight(first, second) >>> REPEAT_SHIFT) != 0;
    }

    public int lastPosition(MemberRef first, MemberRef second) {
        return (int) (weight(first, second) & RECENCY_MASK);
    }

    public int cycleStart(MemberRef member) {
        return cycleStart[indexOf(member)];
    }

    public List<UsedDraw> chronological() {
        return chronological;
    }

    public DrawCost costOf(Draw draw) {
        long total = 0;
        for (Group group : draw.groups()) {
            int[] members = group.members().stream().mapToInt(member -> indexOf(member.id())).toArray();
            for (int first = 0; first < members.length; first++) {
                for (int second = first + 1; second < members.length; second++) {
                    total += weight[members[first]][members[second]];
                }
            }
        }
        return decode(total);
    }

    static DrawCost decode(long total) {
        return new DrawCost(total >>> REPEAT_SHIFT, total & RECENCY_MASK);
    }

    long weight(int first, int second) {
        return weight[first][second];
    }

    int indexOf(MemberRef member) {
        Integer index = indexOf.get(member);
        if (index == null) {
            throw new GroupsDomainException("MEMBER_NOT_IN_ROSTER");
        }
        return index;
    }

    private long weight(MemberRef first, MemberRef second) {
        return weight[indexOf(first)][indexOf(second)];
    }
}
