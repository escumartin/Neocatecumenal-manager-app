package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.service.GetEventService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus;
import io.github.escumartin.neocatecumenal.agenda.domain.EventFixtures;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.PlaceKind;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GetEventServiceTest {

    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, OWN);
    private final Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, OWN);

    private GetEventService service;
    private Event ownEvent;
    private Event otherEvent;

    @BeforeEach
    void setUp() {
        service = new GetEventService(spaces, events);
        ownEvent = stored(OWN);
        otherEvent = stored(OTHER);
    }

    private Event stored(CommunityId community) {
        BookingRequestId request = new BookingRequestId(UUID.randomUUID());
        spaces.book(request.value(), EventBookingState.PENDING);
        return events.save(EventFixtures.roomEvent(EventType.CONVIVENCE, community, LocalDate.of(2030, 5, 12),
                LocalTime.of(9, 0), LocalTime.of(18, 0), request, new UserId(UUID.randomUUID()),
                Instant.parse("2030-05-10T08:30:00Z")));
    }

    private static UUID requestOf(Event event) {
        return ((EventBookingRef.RoomBookingRef) event.booking().orElseThrow()).bookingRequestId().value();
    }

    @Test
    void aRegisteredUserSeesAnEventOfTheirCommunityWithItsBookingAndPlace() {
        EventDetails details = service.get(registered, ownEvent.id());

        assertThat(details.event().id()).isEqualTo(ownEvent.id());
        assertThat(details.booking()).hasValueSatisfying(info -> {
            assertThat(info.status()).isEqualTo(EventBookingStatus.PENDING);
            assertThat(info.placeKind()).isEqualTo(PlaceKind.ROOM);
            assertThat(info.placeName()).isEqualTo(FakeSpaces.ROOM_NAME);
        });
    }

    @Test
    void aRegisteredUserCannotManageWhatTheySee() {
        assertThat(service.get(registered, ownEvent.id()).canManage()).isFalse();
    }

    @Test
    void aModeratorSeesAndManagesAnEventOfTheirCommunity() {
        EventDetails details = service.get(moderator, ownEvent.id());

        assertThat(details.event().id()).isEqualTo(ownEvent.id());
        assertThat(details.canManage()).isTrue();
    }

    @Test
    void aRegisteredUserGetsNotFoundForAnEventOfAnotherCommunity() {
        assertThatThrownBy(() -> service.get(registered, otherEvent.id())).isInstanceOf(EventNotFound.class);
    }

    @Test
    void aModeratorGetsNotFoundForAnEventOfAnotherCommunity() {
        assertThatThrownBy(() -> service.get(moderator, otherEvent.id())).isInstanceOf(EventNotFound.class);
    }

    @Test
    void aMemberOfAParticipantCommunitySeesTheEucharist() {
        Event eucharist = events.save(Event.restore(new EventId(UUID.randomUUID()), EventType.EUCHARIST, OTHER,
                new EventTitle("Eucharist"),
                new EventSchedule.SingleDay(LocalDate.of(2030, 5, 18),
                        new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0))),
                new EventPlace.NoPlace(), EucharistContent.restore(Set.of(OTHER, OWN), OTHER), null,
                new UserId(UUID.randomUUID()), Instant.parse("2030-05-10T08:30:00Z"), 0L));

        EventDetails details = service.get(registered, eucharist.id());

        assertThat(details.event().id()).isEqualTo(eucharist.id());
        assertThat(details.booking()).isEmpty();
    }

    @Test
    void anAdministratorSeesAnyEvent() {
        assertThat(service.get(administrator, otherEvent.id()).event().id()).isEqualTo(otherEvent.id());
    }

    @Test
    void theStatusIsTheCurrentOneAfterTheRequestIsRejectedWithItsReason() {
        spaces.reject(requestOf(ownEvent), "Room under repair");

        EventDetails details = service.get(moderator, ownEvent.id());

        assertThat(details.booking()).hasValueSatisfying(info -> {
            assertThat(info.status()).isEqualTo(EventBookingStatus.REJECTED);
            assertThat(info.rejectionReason()).contains("Room under repair");
        });
    }

    @ParameterizedTest
    @EnumSource(EventBookingState.class)
    void everyBookingStateIsMappedToTheEventBookingStatusOfTheSameName(EventBookingState state) {
        spaces.book(requestOf(ownEvent), state);

        assertThat(service.get(moderator, ownEvent.id()).booking().orElseThrow().status().name())
                .isEqualTo(state.name());
    }

    @Test
    void anEventWhoseBookingWasPurgedIsStillReturnedWithoutBooking() {
        spaces.views.remove(requestOf(ownEvent));

        EventDetails details = service.get(moderator, ownEvent.id());

        assertThat(details.event().id()).isEqualTo(ownEvent.id());
        assertThat(details.booking()).isEmpty();
    }

    @Test
    void anUnknownEventIsNotFound() {
        assertThatThrownBy(() -> service.get(administrator, new EventId(UUID.randomUUID())))
                .isInstanceOf(EventNotFound.class);
    }
}
