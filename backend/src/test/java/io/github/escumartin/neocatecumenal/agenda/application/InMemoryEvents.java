package io.github.escumartin.neocatecumenal.agenda.application;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventPage;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesId;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class InMemoryEvents implements EventRepository {

    final Map<EventId, Event> stored = new LinkedHashMap<>();

    @Override
    public Event save(Event event) {
        stored.put(event.id(), event);
        return event;
    }

    @Override
    public List<Event> saveAll(Collection<Event> events) {
        return events.stream().map(this::save).toList();
    }

    @Override
    public Optional<Event> findById(EventId id) {
        return Optional.ofNullable(stored.get(id)).map(InMemoryEvents::copyOf);
    }

    private static Event copyOf(Event event) {
        return Event.restore(event.id(), event.type(), event.communityId(), event.title(), event.schedule(),
                event.place(), event.content(), event.booking().orElse(null), event.createdBy().orElse(null),
                event.createdAt(), event.version());
    }

    @Override
    public List<Event> findFutureInSeries(SeriesId seriesId, LocalDateTime now) {
        return stored.values().stream()
                .filter(event -> event.content() instanceof WordContent word && seriesId.equals(word.seriesId()))
                .filter(event -> event.schedule().start().isAfter(now))
                .sorted(Comparator.comparing(event -> event.schedule().start()))
                .toList();
    }

    @Override
    public EventPage findUpcoming(CommunityId communityId, LocalDateTime now, int page, int size) {
        List<Event> matching = stored.values().stream()
                .filter(event -> event.communityId().equals(communityId)
                        || event.content() instanceof EucharistContent eucharist
                                && eucharist.participants().contains(communityId))
                .filter(event -> event.schedule().end().isAfter(now))
                .sorted(Comparator.comparing((Event event) -> event.schedule().start()))
                .toList();
        return new EventPage(matching.stream().skip((long) page * size).limit(size).toList(), page, size,
                matching.size());
    }

    @Override
    public Optional<EventId> findConvivenceInMonth(CommunityId communityId, YearMonth month,
            Optional<EventId> excludedId) {
        return stored.values().stream()
                .filter(event -> event.type() == EventType.CONVIVENCE && event.communityId().equals(communityId)
                        && event.content() instanceof ConvivenceContent
                        && YearMonth.from(event.schedule().firstDate()).equals(month)
                        && excludedId.map(excluded -> !excluded.equals(event.id())).orElse(true))
                .map(Event::id).findFirst();
    }

    @Override
    public boolean existsByCommunityOrParticipant(CommunityId communityId) {
        return stored.values().stream().anyMatch(event -> event.communityId().equals(communityId)
                || event.content() instanceof EucharistContent eucharist
                        && eucharist.participants().contains(communityId));
    }

    @Override
    public void delete(Event event) {
        stored.remove(event.id());
    }

    @Override
    public void deleteAll(Collection<Event> events) {
        events.forEach(this::delete);
    }

    @Override
    public int anonymize(UserId userId) {
        int affected = 0;
        for (Event event : List.copyOf(stored.values())) {
            if (event.createdBy().filter(userId::equals).isPresent()) {
                affected++;
                stored.put(event.id(), Event.restore(event.id(), event.type(), event.communityId(), event.title(),
                        event.schedule(), event.place(), event.content(), event.booking().orElse(null), null,
                        event.createdAt(), event.version()));
            }
        }
        return affected;
    }

    @Override
    public int deleteEndedBefore(LocalDate date) {
        int before = stored.size();
        stored.values().removeIf(event -> event.schedule().lastDate().isBefore(date));
        return before - stored.size();
    }
}
