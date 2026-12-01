package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class GroupMembers {

    private GroupMembers() {
    }

    public static GroupMember member(String givenName) {
        return new GroupMember(new MemberRef(UUID.randomUUID()), givenName, Optional.empty(), Optional.empty());
    }

    public static GroupMember member(String givenName, String surnames) {
        return new GroupMember(new MemberRef(UUID.randomUUID()), givenName, Optional.of(surnames), Optional.empty());
    }

    public static List<GroupMember> couple(String firstName, String secondName) {
        MemberRef first = new MemberRef(UUID.randomUUID());
        MemberRef second = new MemberRef(UUID.randomUUID());
        return List.of(new GroupMember(first, firstName, Optional.empty(), Optional.of(second)),
                new GroupMember(second, secondName, Optional.empty(), Optional.of(first)));
    }
}
