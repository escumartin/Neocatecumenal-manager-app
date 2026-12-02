package io.github.escumartin.neocatecumenal.agenda.application;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

final class FakeCommunityDirectory implements CommunityDirectory {

    final Set<CommunityId> missing = new HashSet<>();
    final Set<CommunityId> inactive = new HashSet<>();
    final Map<CommunityId, Integer> numbers = new HashMap<>();
    final List<CommunityId> locked = new ArrayList<>();
    final List<Boolean> workDoneWhenLocked = new ArrayList<>();
    BooleanSupplier workDone = () -> false;

    @Override
    public boolean lockForShare(CommunityId id) {
        locked.add(id);
        workDoneWhenLocked.add(workDone.getAsBoolean());
        return !missing.contains(id);
    }

    @Override
    public Optional<CommunityInfo> find(CommunityId id) {
        return missing.contains(id) ? Optional.empty() : Optional.of(new CommunityInfo(numbers.getOrDefault(id, 1), !inactive.contains(id)));
    }
}
