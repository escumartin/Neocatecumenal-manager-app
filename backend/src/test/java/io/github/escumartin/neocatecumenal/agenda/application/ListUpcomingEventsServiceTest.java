package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetailsPage;
import io.github.escumartin.neocatecumenal.agenda.application.service.ListUpcomingEventsService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus;
import io.github.escumartin.neocatecumenal.agenda.domain.EventFixtures;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.PlaceKind;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ListUpcomingEventsServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, OWN);

    private ListUpcomingEventsService service;

    @BeforeEach
    void setUp() {
        service = new ListUpcomingEventsService(spaces, events, CLOCK);
    }

    private Event word(CommunityId community, LocalDate date, LocalTime start, LocalTime end) {
        BookingRequestId request = new BookingRequestId(UUID.randomUUID());
        spaces.book(request.value(), EventBookingState.PENDING);
        return events.save(EventFixtures.roomEvent(EventType.WORD, community, date, start, end, request,
                new UserId(UUID.randomUUID()), Instant.parse("2030-05-01T08:30:00Z")));
    }

    private Event eucharist(CommunityId holder, Set<CommunityId> participants, LocalDate date) {
        return events.save(Event.restore(new EventId(UUID.randomUUID()), EventType.EUCHARIST, holder,
                new EventTitle("Eucharist"),
                new EventSchedule.SingleDay(date, new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0))),
                new EventPlace.NoPlace(), EucharistContent.restore(participants, holder), null,
                new UserId(UUID.randomUUID()), Instant.parse("2030-05-01T08:30:00Z"), 0L));
    }

    private static List<EventId> ids(EventDetailsPage page) {
        return page.items().stream().map(details -> details.event().id()).toList();
    }

    @Test
    void aRegisteredUserSeesOnlyTheEventsOfTheirCommunityOrderedByStart() {
        Event later = word(OWN, LocalDate.of(2030, 5, 15), LocalTime.of(18, 0), LocalTime.of(20, 0));
        Event earlier = word(OWN, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        word(OTHER, LocalDate.of(2030, 5, 14), LocalTime.of(18, 0), LocalTime.of(20, 0));

        EventDetailsPage page = service.list(registered, null, 0, 50);

        assertThat(ids(page)).containsExactly(earlier.id(), later.id());
        assertThat(page.total()).isEqualTo(2);
    }

    @Test
    void aRegisteredUserSeesTheEucharistsThatIncludeTheirCommunity() {
        Event shared = eucharist(OTHER, Set.of(OTHER, OWN), LocalDate.of(2030, 5, 18));
        eucharist(OTHER, Set.of(OTHER), LocalDate.of(2030, 5, 25));

        assertThat(ids(service.list(registered, null, 0, 50))).containsExactly(shared.id());
    }

    @Test
    void anEventThatAlreadyEndedIsNotListedButOneInProgressIs() {
        word(OWN, LocalDate.of(2030, 5, 10), LocalTime.of(8, 0), LocalTime.of(9, 0));
        Event inProgress = word(OWN, LocalDate.of(2030, 5, 10), LocalTime.of(10, 0), LocalTime.of(12, 0));

        assertThat(ids(service.list(registered, null, 0, 50))).containsExactly(inProgress.id());
    }

    @Test
    void theBookingsOfThePageAreAskedFromSpacesInASingleCall() {
        word(OWN, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        word(OWN, LocalDate.of(2030, 5, 14), LocalTime.of(18, 0), LocalTime.of(20, 0));
        word(OWN, LocalDate.of(2030, 5, 15), LocalTime.of(18, 0), LocalTime.of(20, 0));

        service.list(registered, null, 0, 50);

        assertThat(spaces.bookingQueries).hasSize(1);
        assertThat(spaces.bookingQueries.getFirst()).hasSize(3);
    }

    @Test
    void eachEventCarriesItsBookingStatusPlaceAndRejectionReason() {
        Event event = word(OWN, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        spaces.reject(((EventBookingRef.RoomBookingRef) event.booking().orElseThrow()).bookingRequestId().value(),
                "Room under repair");

        EventDetails details = service.list(registered, null, 0, 50).items().getFirst();

        assertThat(details.booking()).hasValueSatisfying(info -> {
            assertThat(info.status()).isEqualTo(EventBookingStatus.REJECTED);
            assertThat(info.rejectionReason()).contains("Room under repair");
            assertThat(info.placeKind()).isEqualTo(PlaceKind.ROOM);
            assertThat(info.placeId()).isEqualTo(FakeSpaces.ROOM_ID);
            assertThat(info.placeName()).isEqualTo(FakeSpaces.ROOM_NAME);
            assertThat(info.holder()).isEqualTo(new CommunityId(spaces.holder));
        });
    }

    @Test
    void anEventWhoseBookingWasPurgedIsListedWithoutBooking() {
        Event event = word(OWN, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        spaces.views.remove(((EventBookingRef.RoomBookingRef) event.booking().orElseThrow()).bookingRequestId()
                .value());

        EventDetails details = service.list(registered, null, 0, 50).items().getFirst();

        assertThat(details.event().id()).isEqualTo(event.id());
        assertThat(details.booking()).isEmpty();
    }

    @Test
    void anAdministratorMustChooseACommunity() {
        assertThatThrownBy(() -> service.list(administrator, null, 0, 50))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_REQUIRED");
                });
        assertThat(spaces.bookingQueries).isEmpty();
    }

    @Test
    void anAdministratorSeesTheChosenCommunity() {
        Event event = word(OTHER, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        word(OWN, LocalDate.of(2030, 5, 14), LocalTime.of(18, 0), LocalTime.of(20, 0));

        assertThat(ids(service.list(administrator, OTHER, 0, 50))).containsExactly(event.id());
    }

    @Test
    void aRegisteredUserAskingForAnotherCommunityIsForbidden() {
        assertThatThrownBy(() -> service.list(registered, OTHER, 0, 50)).isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void aModeratorAskingForAnotherCommunityIsForbidden() {
        assertThatThrownBy(() -> service.list(moderator, OTHER, 0, 50)).isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void canManageIsComputedForTheCaller() {
        word(OWN, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        eucharist(OTHER, Set.of(OTHER, OWN), LocalDate.of(2030, 5, 18));

        assertThat(service.list(registered, null, 0, 50).items()).extracting(EventDetails::canManage)
                .containsExactly(false, false);
        assertThat(service.list(moderator, null, 0, 50).items()).extracting(EventDetails::canManage)
                .containsExactly(true, true);
        assertThat(service.list(administrator, OWN, 0, 50).items()).extracting(EventDetails::canManage)
                .containsExactly(true, true);
    }

    @Test
    void theListIsPaginated() {
        word(OWN, LocalDate.of(2030, 5, 13), LocalTime.of(18, 0), LocalTime.of(20, 0));
        word(OWN, LocalDate.of(2030, 5, 14), LocalTime.of(18, 0), LocalTime.of(20, 0));
        Event last = word(OWN, LocalDate.of(2030, 5, 15), LocalTime.of(18, 0), LocalTime.of(20, 0));

        EventDetailsPage page = service.list(registered, null, 1, 2);

        assertThat(ids(page)).containsExactly(last.id());
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.total()).isEqualTo(3);
    }

    @Test
    void aCommunityWithoutUpcomingEventsGetsAnEmptyPage() {
        EventDetailsPage page = service.list(registered, null, 0, 50);

        assertThat(page.items()).isEmpty();
        assertThat(page.total()).isZero();
        assertThat(page.size()).isEqualTo(50);
    }

    @Test
    void listingIsLoggedAtDebugNotAtInfo() {
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory
                .getLogger(ListUpcomingEventsService.class);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender =
                new ch.qos.logback.core.read.ListAppender<>();
        ch.qos.logback.classic.Level previous = logger.getLevel();
        logger.setLevel(ch.qos.logback.classic.Level.TRACE);
        appender.start();
        logger.addAppender(appender);
        try {
            service.list(registered, null, 0, 50);
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }

        assertThat(appender.list).singleElement()
                .satisfies(event -> assertThat(event.getLevel()).isEqualTo(ch.qos.logback.classic.Level.DEBUG));
    }
}
