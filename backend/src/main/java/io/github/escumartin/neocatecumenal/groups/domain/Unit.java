package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public sealed interface Unit permits Unit.Couple, Unit.Single {

    List<GroupMember> members();

    record Couple(GroupMember first, GroupMember second) implements Unit {

        @Override
        public List<GroupMember> members() {
            return List.of(first, second);
        }
    }

    record Single(GroupMember member) implements Unit {

        @Override
        public List<GroupMember> members() {
            return List.of(member);
        }
    }

    static List<Unit> fromRoster(List<GroupMember> roster) {
        Map<MemberRef, GroupMember> byId = new HashMap<>();
        roster.forEach(member -> byId.put(member.id(), member));
        Set<MemberRef> placed = new HashSet<>();
        List<Unit> units = new ArrayList<>();
        for (GroupMember member : roster) {
            if (placed.contains(member.id())) {
                continue;
            }
            GroupMember spouse = member.spouse().map(byId::get)
                    .filter(candidate -> candidate.spouse().filter(member.id()::equals).isPresent())
                    .orElse(null);
            placed.add(member.id());
            if (spouse == null) {
                units.add(new Single(member));
            } else {
                placed.add(spouse.id());
                units.add(new Couple(member, spouse));
            }
        }
        return units;
    }
}
