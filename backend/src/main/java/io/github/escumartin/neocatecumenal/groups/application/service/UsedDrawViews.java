package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.UsedDrawView;
import io.github.escumartin.neocatecumenal.groups.domain.Group;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.Unit;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.util.List;
import java.util.stream.IntStream;

final class UsedDrawViews {

    private UsedDrawViews() {
    }

    static UsedDrawView of(UsedDraw draw, List<GroupMember> roster) {
        List<Group> groups = IntStream.rangeClosed(1, draw.groupCount())
                .mapToObj(number -> new Group(number, spousesTogether(roster.stream()
                        .filter(member -> Integer.valueOf(number).equals(draw.groupOf().get(member.id()))).toList())))
                .toList();
        return new UsedDrawView(draw.id(), draw.markedAt(), groups);
    }

    private static List<GroupMember> spousesTogether(List<GroupMember> members) {
        return Unit.fromRoster(members).stream().flatMap(unit -> unit.members().stream()).toList();
    }
}
