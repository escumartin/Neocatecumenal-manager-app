package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.application.service.AgendaApiAdapter;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventFixtures;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AgendaApiHistoryTest {

    private final EventRepository events = mock(EventRepository.class);
    private final AgendaApiAdapter api = new AgendaApiAdapter(events);
    private final UUID community = UUID.randomUUID();

    @Test
    void reportsHistoryWhenTheCommunityHasEvents() {
        when(events.existsByCommunityOrParticipant(new CommunityId(community))).thenReturn(true);

        assertThat(api.hasEventsFor(community)).isTrue();
    }

    @Test
    void reportsNoHistoryWhenTheCommunityHasNoEvents() {
        when(events.existsByCommunityOrParticipant(new CommunityId(community))).thenReturn(false);

        assertThat(api.hasEventsFor(community)).isFalse();
    }

    @Test
    void asksTheRepositoryAboutTheGivenCommunityOnly() {
        api.hasEventsFor(community);

        verify(events).existsByCommunityOrParticipant(new CommunityId(community));
    }

    @Test
    void countsTheEventsAHolderCommunityOwns() {
        InMemoryEvents stored = new InMemoryEvents();
        CommunityId holder = new CommunityId(UUID.randomUUID());
        stored.save(EventFixtures.wordOn(LocalDate.of(2030, 5, 13), new UserId(UUID.randomUUID()),
                Instant.parse("2030-05-01T08:30:00Z")));
        stored.save(Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, holder, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(LocalDate.of(2030, 5, 13),
                        new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0))),
                new EventPlace.NoPlace(), new WordContent(new Readings("Psalm 1"), null), null, null,
                Instant.parse("2030-05-01T08:30:00Z"), 0L));

        assertThat(new AgendaApiAdapter(stored).hasEventsFor(holder.value())).isTrue();
    }

    @Test
    void countsTheEucharistsACommunityOnlyParticipatesIn() {
        InMemoryEvents stored = new InMemoryEvents();
        CommunityId holder = new CommunityId(UUID.randomUUID());
        CommunityId participant = new CommunityId(community);
        stored.save(Event.restore(new EventId(UUID.randomUUID()), EventType.EUCHARIST, holder,
                new EventTitle("Eucharist"),
                new EventSchedule.SingleDay(LocalDate.of(2030, 5, 18),
                        new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0))),
                new EventPlace.NoPlace(), EucharistContent.restore(Set.of(holder, participant), holder), null, null,
                Instant.parse("2030-05-01T08:30:00Z"), 0L));

        assertThat(new AgendaApiAdapter(stored).hasEventsFor(community)).isTrue();
        assertThat(new AgendaApiAdapter(stored).hasEventsFor(UUID.randomUUID())).isFalse();
    }
}
