package io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.model.RandomGroup;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroupMember;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroups;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.Group;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;

final class RandomGroupsMapper {

    private RandomGroupsMapper() {
    }

    static RandomGroups toApi(Draw draw) {
        return new RandomGroups(draw.groups().stream().map(RandomGroupsMapper::toApi).toList());
    }

    private static RandomGroup toApi(Group group) {
        return new RandomGroup(group.number(), group.members().stream().map(RandomGroupsMapper::toApi).toList());
    }

    private static RandomGroupMember toApi(GroupMember member) {
        return new RandomGroupMember(member.givenName()).surnames(member.surnames().orElse(null));
    }
}
