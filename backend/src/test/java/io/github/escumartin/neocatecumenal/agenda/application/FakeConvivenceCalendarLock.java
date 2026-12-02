package io.github.escumartin.neocatecumenal.agenda.application;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.ConvivenceCalendarLock;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

final class FakeConvivenceCalendarLock implements ConvivenceCalendarLock {

    record Lock(CommunityId community, YearMonth month) {
    }

    final List<Lock> locks = new ArrayList<>();

    @Override
    public void lock(CommunityId communityId, YearMonth month) {
        locks.add(new Lock(communityId, month));
    }
}
