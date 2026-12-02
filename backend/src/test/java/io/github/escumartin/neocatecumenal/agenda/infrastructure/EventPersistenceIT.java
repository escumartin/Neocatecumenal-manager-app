package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventPage;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingId;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.PassageContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Price;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueKind;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class EventPersistenceIT {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 10, 0);
    private static final Instant AT = Instant.parse("2030-05-10T08:00:00Z");
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(20, 30));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final UserId CREATOR = new UserId(UUID.randomUUID());

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private EventRepository events;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate event cascade");
    }

    private Event event(EventType type, CommunityId owner, EventSchedule schedule, EventPlace place,
            EventContent content, EventBookingRef booking) {
        return Event.restore(new EventId(UUID.randomUUID()), type, owner, new EventTitle("Palabra"), schedule, place,
                content, booking, CREATOR, AT, 0L);
    }

    private static Event retitled(Event event, String title) {
        return Event.restore(event.id(), event.type(), event.communityId(), new EventTitle(title), event.schedule(),
                event.place(), event.content(), event.booking().orElse(null), event.createdBy().orElse(null),
                event.createdAt(), event.version());
    }

    private Event word(LocalDate date, SeriesId series) {
        return event(EventType.WORD, OWN, new EventSchedule.SingleDay(date, SLOT),
                new EventPlace.RoomPlace(new RoomId(UUID.randomUUID())),
                new WordContent(new Readings("Psalm 1"), series),
                new EventBookingRef.RoomBookingRef(new BookingRequestId(UUID.randomUUID()), Optional.empty()));
    }

    private Event eucharist(CommunityId holder, Set<CommunityId> participants, LocalDate date) {
        return event(EventType.EUCHARIST, holder, new EventSchedule.SingleDay(date, SLOT), new EventPlace.NoPlace(),
                new EucharistContent(participants, holder), null);
    }

    private Event convivence(CommunityId owner, LocalDate date) {
        return event(EventType.CONVIVENCE, owner, new EventSchedule.SingleDay(date, SLOT), new EventPlace.NoPlace(),
                ConvivenceContent.of(new ConvivenceBody("Bring food"), new Price(new BigDecimal("15.50"))), null);
    }

    @Test
    void savesAndReadsAWordWithItsRoomBookingAndSeries() {
        SeriesId series = new SeriesId(UUID.randomUUID());
        BookingId occurrence = new BookingId(UUID.randomUUID());
        Event saved = events.save(event(EventType.WORD, OWN, new EventSchedule.SingleDay(LocalDate.of(2030, 5, 13), SLOT),
                new EventPlace.RoomPlace(new RoomId(UUID.randomUUID())), new WordContent(new Readings("Psalm 1"), series),
                new EventBookingRef.RoomBookingRef(new BookingRequestId(UUID.randomUUID()), Optional.of(occurrence))));

        Event found = events.findById(saved.id()).orElseThrow();

        assertThat(found.type()).isEqualTo(EventType.WORD);
        assertThat(found.schedule()).isEqualTo(saved.schedule());
        assertThat(found.place()).isEqualTo(saved.place());
        assertThat(found.content()).isEqualTo(saved.content());
        assertThat(found.booking()).isEqualTo(saved.booking());
        assertThat(found.createdBy()).contains(CREATOR);
    }

    @Test
    void savesAndReadsAConvivenceWithBodyPriceAndAVenue() {
        LocalDate saturday = LocalDate.of(2030, 5, 18);
        Event saved = events.save(event(EventType.CONVIVENCE, OWN, new EventSchedule.FullDays(saturday, saturday.plusDays(1)),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.RESTAURANT),
                ConvivenceContent.of(new ConvivenceBody("Bring food"), new Price(new BigDecimal("15.50"))),
                new EventBookingRef.VenueBookingRef(new VenueBookingId(UUID.randomUUID()))));

        Event found = events.findById(saved.id()).orElseThrow();

        assertThat(found.schedule()).isEqualTo(saved.schedule());
        assertThat(found.place()).isEqualTo(saved.place());
        assertThat(found.booking()).isEqualTo(saved.booking());
        ConvivenceContent content = (ConvivenceContent) found.content();
        assertThat(content.body()).isEqualTo(new ConvivenceBody("Bring food"));
        assertThat(content.price().euros()).isEqualByComparingTo("15.50");
    }

    @Test
    void savesAndReadsAnEucharistWithItsParticipants() {
        Event saved = events.save(eucharist(OTHER, Set.of(OWN, OTHER), LocalDate.of(2030, 5, 18)));

        Event found = events.findById(saved.id()).orElseThrow();

        EucharistContent content = (EucharistContent) found.content();
        assertThat(content.participants()).containsExactlyInAnyOrder(OWN, OTHER);
        assertThat(content.holder()).isEqualTo(OTHER);
        assertThat(found.communityId()).isEqualTo(OTHER);
        assertThat(found.booking()).isEmpty();
    }

    @Test
    void savesAndReadsAPassage() {
        LocalDate friday = LocalDate.of(2030, 5, 17);
        Event saved = events.save(event(EventType.PASSAGE, OWN, new EventSchedule.FullDays(friday, friday.plusDays(2)),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.HOTEL), new PassageContent(),
                null));

        assertThat(events.findById(saved.id()).orElseThrow().content()).isEqualTo(new PassageContent());
    }

    @Test
    void replacingTheParticipantsOfAnEucharistPersistsTheNewSet() {
        Event saved = events.save(eucharist(OWN, Set.of(OWN, OTHER), LocalDate.of(2030, 5, 18)));
        CommunityId third = new CommunityId(UUID.randomUUID());
        Event loaded = events.findById(saved.id()).orElseThrow();
        Event changed = Event.restore(loaded.id(), loaded.type(), OWN, loaded.title(), loaded.schedule(),
                loaded.place(), new EucharistContent(Set.of(OWN, third), OWN), null, CREATOR, AT, loaded.version());

        events.save(changed);

        assertThat(((EucharistContent) events.findById(saved.id()).orElseThrow().content()).participants())
                .containsExactlyInAnyOrder(OWN, third);
        assertThat(jdbc.queryForObject("select count(*) from event_participant", Integer.class)).isEqualTo(2);
    }

    @Test
    void theVersionGrowsOnEverySave() {
        Event saved = events.save(word(LocalDate.of(2030, 5, 13), null));

        Event loaded = events.findById(saved.id()).orElseThrow();
        Event updated = events.save(retitled(loaded, "Penitencial"));

        assertThat(saved.version()).isZero();
        assertThat(updated.version()).isGreaterThan(loaded.version());
    }

    @Test
    void savingAStaleVersionIsAConcurrentModification() {
        Event saved = events.save(word(LocalDate.of(2030, 5, 13), null));
        Event first = events.findById(saved.id()).orElseThrow();
        Event second = events.findById(saved.id()).orElseThrow();
        events.save(retitled(first, "Penitencial"));

        assertThatThrownBy(() -> events.save(retitled(second, "Palabra 2")))
                .isInstanceOf(ConcurrentModification.class);
    }

    @Test
    void upcomingEventsAreThoseNotEndedYetOrderedByEffectiveStart() {
        Event later = events.save(word(LocalDate.of(2030, 5, 20), null));
        Event soon = events.save(word(LocalDate.of(2030, 5, 13), null));
        events.save(word(LocalDate.of(2030, 5, 9), null));
        Event weekend = events.save(event(EventType.PASSAGE, OWN,
                new EventSchedule.FullDays(LocalDate.of(2030, 5, 17), LocalDate.of(2030, 5, 19)),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.HOTEL), new PassageContent(), null));

        EventPage page = events.findUpcoming(OWN, NOW, 0, 10);

        assertThat(page.items()).extracting(Event::id).containsExactly(soon.id(), weekend.id(), later.id());
        assertThat(page.total()).isEqualTo(3);
    }

    @Test
    void anEventInProgressTodayIsStillUpcomingUntilItEnds() {
        Event today = events.save(word(LocalDate.of(2030, 5, 10), null));

        assertThat(events.findUpcoming(OWN, LocalDateTime.of(2030, 5, 10, 20, 0), 0, 10).items())
                .extracting(Event::id).containsExactly(today.id());
        assertThat(events.findUpcoming(OWN, LocalDateTime.of(2030, 5, 10, 20, 30), 0, 10).items()).isEmpty();
    }

    @Test
    void upcomingEventsIncludeTheEucharistsWhereTheCommunityParticipates() {
        Event shared = events.save(eucharist(OTHER, Set.of(OTHER, OWN), LocalDate.of(2030, 5, 18)));
        events.save(eucharist(OTHER, Set.of(OTHER), LocalDate.of(2030, 5, 25)));
        Event own = events.save(word(LocalDate.of(2030, 5, 13), null));

        assertThat(events.findUpcoming(OWN, NOW, 0, 10).items()).extracting(Event::id)
                .containsExactly(own.id(), shared.id());
    }

    @Test
    void upcomingEventsArePaginated() {
        for (int week = 0; week < 5; week++) {
            events.save(word(LocalDate.of(2030, 5, 13).plusWeeks(week), null));
        }

        EventPage second = events.findUpcoming(OWN, NOW, 1, 2);

        assertThat(second.items()).hasSize(2);
        assertThat(second.page()).isEqualTo(1);
        assertThat(second.size()).isEqualTo(2);
        assertThat(second.total()).isEqualTo(5);
        assertThat(events.findUpcoming(OWN, NOW, 2, 2).items()).hasSize(1);
    }

    @Test
    void findsTheFutureOccurrencesOfASeriesInOrder() {
        SeriesId series = new SeriesId(UUID.randomUUID());
        events.save(word(LocalDate.of(2030, 5, 6), series));
        Event second = events.save(word(LocalDate.of(2030, 5, 20), series));
        Event first = events.save(word(LocalDate.of(2030, 5, 13), series));
        events.save(word(LocalDate.of(2030, 5, 14), new SeriesId(UUID.randomUUID())));

        assertThat(events.findFutureInSeries(series, NOW)).extracting(Event::id)
                .containsExactly(first.id(), second.id());
    }

    @Test
    void findsTheConvivenceOfACommunityInAMonthExcludingOneEvent() {
        Event existing = events.save(convivence(OWN, LocalDate.of(2030, 5, 19)));
        events.save(convivence(OTHER, LocalDate.of(2030, 5, 12)));

        assertThat(events.findConvivenceInMonth(OWN, YearMonth.of(2030, 5), Optional.empty()))
                .contains(existing.id());
        assertThat(events.findConvivenceInMonth(OWN, YearMonth.of(2030, 5), Optional.of(existing.id()))).isEmpty();
        assertThat(events.findConvivenceInMonth(OWN, YearMonth.of(2030, 6), Optional.empty())).isEmpty();
    }

    @Test
    void theConvivenceMonthIsTheMonthOfItsStart() {
        LocalDate saturday = LocalDate.of(2030, 6, 29);
        Event weekend = events.save(event(EventType.CONVIVENCE, OWN,
                new EventSchedule.FullDays(saturday, saturday.plusDays(1)),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.HOTEL),
                ConvivenceContent.of(new ConvivenceBody("Bring food"), new Price(BigDecimal.TEN)), null));

        assertThat(events.findConvivenceInMonth(OWN, YearMonth.of(2030, 6), Optional.empty())).contains(weekend.id());
        assertThat(events.findConvivenceInMonth(OWN, YearMonth.of(2030, 7), Optional.empty())).isEmpty();
    }

    @Test
    void knowsWhetherACommunityIsOwnerOrParticipantOfAnyEvent() {
        events.save(eucharist(OTHER, Set.of(OTHER, OWN), LocalDate.of(2030, 5, 18)));

        assertThat(events.existsByCommunityOrParticipant(OWN)).isTrue();
        assertThat(events.existsByCommunityOrParticipant(OTHER)).isTrue();
        assertThat(events.existsByCommunityOrParticipant(new CommunityId(UUID.randomUUID()))).isFalse();
    }

    @Test
    void deletesOneEventAndItsParticipants() {
        Event shared = events.save(eucharist(OTHER, Set.of(OTHER, OWN), LocalDate.of(2030, 5, 18)));

        events.delete(shared);

        assertThat(events.findById(shared.id())).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from event_participant", Integer.class)).isZero();
    }

    @Test
    void deletesSeveralEventsAtOnce() {
        Event first = events.save(word(LocalDate.of(2030, 5, 13), null));
        Event second = events.save(word(LocalDate.of(2030, 5, 20), null));
        Event kept = events.save(word(LocalDate.of(2030, 5, 27), null));

        events.deleteAll(List.of(first, second));

        assertThat(jdbc.queryForObject("select count(*) from event", Integer.class)).isEqualTo(1);
        assertThat(events.findById(kept.id())).isPresent();
    }

    @Test
    void anonymizesTheCreatorOfTheEventsHeCreated() {
        Event saved = events.save(word(LocalDate.of(2030, 5, 13), null));

        assertThat(events.anonymize(CREATOR)).isEqualTo(1);

        assertThat(events.findById(saved.id()).orElseThrow().createdBy()).isEmpty();
    }

    @Test
    void deletesTheEventsEndedBeforeTheGivenDateUsingTheEndDateWhenThereIsOne() {
        events.save(word(LocalDate.of(2030, 1, 1), null));
        Event weekendEndingLater = events.save(event(EventType.PASSAGE, OWN,
                new EventSchedule.FullDays(LocalDate.of(2030, 4, 26), LocalDate.of(2030, 4, 28)),
                new EventPlace.VenuePlace(new VenueId(UUID.randomUUID()), VenueKind.HOTEL), new PassageContent(), null));
        Event shared = events.save(eucharist(OTHER, Set.of(OTHER, OWN), LocalDate.of(2030, 1, 5)));

        int deleted = events.deleteEndedBefore(LocalDate.of(2030, 4, 27));

        assertThat(deleted).isEqualTo(2);
        assertThat(events.findById(weekendEndingLater.id())).isPresent();
        assertThat(events.findById(shared.id())).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from event_participant", Integer.class)).isZero();
    }
}
