package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.agenda.application.service.DeleteEventService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class DeleteEventServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor otherModerator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OTHER);
    private final Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, OTHER);

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(DeleteEventService.class);

    private DeleteEventService service;
    private BookingRequestId request;
    private Event word;

    @BeforeEach
    void setUp() {
        appender.start();
        logger.addAppender(appender);
        service = new DeleteEventService(spaces, events, CLOCK);
        request = new BookingRequestId(UUID.randomUUID());
        spaces.book(request.value(), EventBookingState.PENDING);
        word = events.save(wordOn(LocalDate.of(2030, 5, 13), new EventBookingRef.RoomBookingRef(request,
                Optional.empty())));
    }

    @AfterEach
    void detachAppender() {
        logger.detachAppender(appender);
    }

    private Event wordOn(LocalDate date, EventBookingRef booking) {
        return Event.restore(new EventId(UUID.randomUUID()), EventType.WORD, OWN, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(date, new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0))),
                new EventPlace.RoomPlace(new RoomId(UUID.randomUUID())), new WordContent(new Readings("Psalm 1"),
                        null), booking, moderator.userId(), Instant.parse("2030-05-01T08:30:00Z"), 0L);
    }

    @Test
    void deletingAnEventCancelsItsBookingOnBehalfOfTheActor() {
        service.delete(moderator, word.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).doesNotContainKey(word.id());
        assertThat(spaces.cancelled).containsExactly(
                new io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef(request.value(),
                        Optional.empty()));
    }

    @Test
    void anEventWhoseBookingAlreadyStartedIsDeletedAnyway() {
        spaces.cancelOutcome = CancelOutcome.ALREADY_STARTED;
        Event started = events.save(wordOn(LocalDate.of(2030, 5, 6), word.booking().orElse(null)));

        service.delete(moderator, started.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).doesNotContainKey(started.id());
    }

    @Test
    void anEventWhoseBookingAlreadyStartedLeavesAWarningWithTheEventId() {
        spaces.cancelOutcome = CancelOutcome.ALREADY_STARTED;
        Event started = events.save(wordOn(LocalDate.of(2030, 5, 6), word.booking().orElse(null)));

        service.delete(moderator, started.id(), EditScope.OCCURRENCE);

        assertThat(appender.list).filteredOn(entry -> entry.getLevel() == Level.WARN).singleElement()
                .satisfies(entry -> {
                    assertThat(entry.getFormattedMessage()).isEqualTo("Evento borrado con su reserva ya iniciada");
                    assertThat(entry.getKeyValuePairs()).anySatisfy(pair -> {
                        assertThat(pair.key).isEqualTo("eventId");
                        assertThat(pair.value).isEqualTo(started.id().value());
                    });
                });
    }

    @Test
    void anEventWhoseBookingIsCancelledLeavesNoWarning() {
        service.delete(moderator, word.id(), EditScope.OCCURRENCE);

        assertThat(appender.list).noneMatch(entry -> entry.getLevel() == Level.WARN);
    }

    @Test
    void anEventWithoutBookingIsDeletedWithoutCallingSpaces() {
        Event free = events.save(wordOn(LocalDate.of(2030, 5, 14), null));

        service.delete(moderator, free.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).doesNotContainKey(free.id());
        assertThat(spaces.cancelled).isEmpty();
    }

    @Test
    void aModeratorOfAnotherCommunityGetsNotFoundAndNothingChanges() {
        assertThatThrownBy(() -> service.delete(otherModerator, word.id(), EditScope.OCCURRENCE))
                .isInstanceOf(EventNotFound.class);
        assertThat(events.stored).containsKey(word.id());
        assertThat(spaces.cancelled).isEmpty();
    }

    @Test
    void aRegisteredUserOfTheCommunityIsForbidden() {
        assertThatThrownBy(() -> service.delete(registered, word.id(), EditScope.OCCURRENCE))
                .isInstanceOf(AgendaForbidden.class);
        assertThat(events.stored).containsKey(word.id());
        assertThat(spaces.cancelled).isEmpty();
    }

    @Test
    void anAdministratorDeletesAnyEvent() {
        service.delete(administrator, word.id(), EditScope.OCCURRENCE);

        assertThat(events.stored).doesNotContainKey(word.id());
    }

    @Test
    void theSeriesScopeIsRejectedForAnEventWithoutSeries() {
        assertThatThrownBy(() -> service.delete(moderator, word.id(), EditScope.SERIES))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("scope");
                    assertThat(failure.code()).isEqualTo("RECURRENCE_NOT_ALLOWED");
                });
        assertThat(events.stored).containsKey(word.id());
        assertThat(spaces.cancelled).isEmpty();
    }

    @Test
    void anUnknownEventIsNotFound() {
        assertThatThrownBy(() -> service.delete(administrator, new EventId(UUID.randomUUID()),
                EditScope.OCCURRENCE)).isInstanceOf(EventNotFound.class);
    }
}
