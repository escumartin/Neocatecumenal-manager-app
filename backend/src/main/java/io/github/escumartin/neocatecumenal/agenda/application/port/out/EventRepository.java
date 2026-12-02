package io.github.escumartin.neocatecumenal.agenda.application.port.out;

import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesId;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EventRepository {

    Event save(Event event);

    List<Event> saveAll(Collection<Event> events);

    Optional<Event> findById(EventId id);

    List<Event> findFutureInSeries(SeriesId seriesId, LocalDateTime now);

    EventPage findUpcoming(CommunityId communityId, LocalDateTime now, int page, int size);

    Optional<EventId> findConvivenceInMonth(CommunityId communityId, YearMonth month, Optional<EventId> excludedId);

    boolean existsByCommunityOrParticipant(CommunityId communityId);

    void delete(Event event);

    void deleteAll(Collection<Event> events);

    int anonymize(UserId userId);

    int deleteEndedBefore(LocalDate date);
}
