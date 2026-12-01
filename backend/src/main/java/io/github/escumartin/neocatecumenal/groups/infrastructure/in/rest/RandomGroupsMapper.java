package io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.model.RandomGroup;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroupMember;
import io.github.escumartin.neocatecumenal.generated.model.MemberUsedRandomGroups;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroups;
import io.github.escumartin.neocatecumenal.generated.model.UsedRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GeneratedDraw;
import io.github.escumartin.neocatecumenal.groups.application.port.in.MemberUsedDrawView;
import io.github.escumartin.neocatecumenal.groups.application.port.in.UsedDrawView;
import io.github.escumartin.neocatecumenal.groups.domain.Group;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

final class RandomGroupsMapper {

    private RandomGroupsMapper() {
    }

    static RandomGroups toApi(GeneratedDraw generated) {
        return new RandomGroups(generated.draw().groups().stream().map(RandomGroupsMapper::toApi).toList())
                .unevenSizes(generated.draw().unevenSizes() ? Boolean.TRUE : null)
                .drawToken(generated.drawToken().orElse(null));
    }

    static UsedRandomGroups toApi(UsedDrawView draw) {
        return new UsedRandomGroups(draw.id(), OffsetDateTime.ofInstant(draw.markedAt(), ZoneOffset.UTC),
                draw.groups().stream().map(RandomGroupsMapper::toApi).toList());
    }

    static MemberUsedRandomGroups toApi(MemberUsedDrawView draw) {
        return new MemberUsedRandomGroups(OffsetDateTime.ofInstant(draw.markedAt(), ZoneOffset.UTC),
                draw.groupNumber(), IntStream.range(0, draw.companions().size())
                        .mapToObj(index -> toApi(draw.companions(), index)).toList());
    }

    static RandomGroup toApi(Group group) {
        List<GroupMember> members = group.members();
        return new RandomGroup(group.number(), IntStream.range(0, members.size())
                .mapToObj(index -> toApi(members, index)).toList());
    }

    private static RandomGroupMember toApi(List<GroupMember> members, int index) {
        GroupMember member = members.get(index);
        boolean marriedWithNext = index + 1 < members.size()
                && member.spouse().filter(members.get(index + 1).id()::equals).isPresent();
        return new RandomGroupMember(member.givenName()).surnames(member.surnames().orElse(null))
                .marriedWithNext(marriedWithNext ? Boolean.TRUE : null);
    }
}
