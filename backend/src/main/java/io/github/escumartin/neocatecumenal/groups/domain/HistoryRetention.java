package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class HistoryRetention {

    public static final int MAX_RETAINED = 60;

    private static final Comparator<UsedDraw> NEWEST_FIRST = Comparator.comparing(UsedDraw::markedAt)
            .thenComparing(UsedDraw::id).reversed();

    private HistoryRetention() {
    }

    public static Set<UUID> toPurge(List<UsedDraw> draws, List<GroupMember> roster) {
        Set<MemberRef> current = roster.stream().map(GroupMember::id).collect(Collectors.toSet());
        Set<UUID> purge = new HashSet<>();
        List<UsedDraw> retained = draws.stream()
                .filter(draw -> {
                    boolean sized = draw.groupOf().keySet().stream().filter(current::contains).count() >= 2;
                    if (!sized) {
                        purge.add(draw.id());
                    }
                    return sized;
                })
                .sorted(NEWEST_FIRST)
                .toList();
        retained.stream().skip(MAX_RETAINED).forEach(draw -> purge.add(draw.id()));
        return purge;
    }
}
