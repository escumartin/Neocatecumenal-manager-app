package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.List;

public record Group(int number, List<GroupMember> members) {

    public Group {
        members = List.copyOf(members);
    }
}
