package io.github.escumartin.neocatecumenal.agenda.application.port.out;

import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import java.time.YearMonth;

public interface ConvivenceCalendarLock {

    void lock(CommunityId communityId, YearMonth month);
}
