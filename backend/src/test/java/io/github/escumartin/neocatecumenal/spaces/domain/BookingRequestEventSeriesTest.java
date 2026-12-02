package io.github.escumartin.neocatecumenal.spaces.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BookingRequestEventSeriesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 10, 0);
    private static final Instant AT = Instant.parse("2030-05-10T08:00:00Z");
    private static final LocalDate FIRST = LocalDate.of(2030, 5, 14);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());
    private static final UserId CREATOR = new UserId(UUID.randomUUID());

    private static List<SeriesOccurrence> weeklyOccurrences(int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(week -> new SeriesOccurrence(new EventId(UUID.randomUUID()), FIRST.plusWeeks(week)))
                .toList();
    }

    private static BookingRequest series(int count) {
        return BookingRequest.forEventSeries(CREATOR, OWN, ROOM, weeklyOccurrences(count), SLOT,
                new Reason("Weekly word"), null, NOW, AT);
    }

    private static Actor actor(ActorRole role, CommunityId community) {
        return new Actor(new UserId(UUID.randomUUID()), role, community);
    }

    @Test
    void anEventSeriesCreatesOnePendingBookingPerOccurrenceWithItsEvent() {
        List<SeriesOccurrence> occurrences = weeklyOccurrences(3);

        BookingRequest request = BookingRequest.forEventSeries(CREATOR, OWN, ROOM, occurrences, SLOT,
                new Reason("Weekly word"), null, NOW, AT);

        assertThat(request.status()).isEqualTo(BookingRequestStatus.PENDING);
        assertThat(request.bookings()).hasSize(3);
        assertThat(request.bookings()).extracting(Booking::date)
                .containsExactlyElementsOf(occurrences.stream().map(SeriesOccurrence::date).toList());
        assertThat(request.bookings()).extracting(Booking::eventId)
                .containsExactlyElementsOf(occurrences.stream().map(SeriesOccurrence::eventId).toList());
        assertThat(request.bookings()).allSatisfy(booking -> assertThat(booking.status())
                .isEqualTo(BookingStatus.PENDING));
        assertThat(request.firstDate()).isEqualTo(FIRST);
        assertThat(request.lastDate()).isEqualTo(FIRST.plusWeeks(2));
        assertThat(request.eventId()).isEmpty();
        assertThat(request.requestedBy()).contains(CREATOR);
    }

    @Test
    void anEventSeriesKeepsItsWeeklyRecurrence() {
        WeeklyRecurrence recurrence = new WeeklyRecurrence(FIRST.plusWeeks(2));

        BookingRequest request = BookingRequest.forEventSeries(CREATOR, OWN, ROOM, weeklyOccurrences(3), SLOT,
                new Reason("Weekly word"), recurrence, NOW, AT);

        assertThat(request.recurrence()).contains(recurrence);
    }

    @Test
    void anEventSeriesRefusesAnEmptyOccurrenceList() {
        assertThatThrownBy(() -> BookingRequest.forEventSeries(CREATOR, OWN, ROOM, List.of(), SLOT,
                new Reason("Weekly word"), null, NOW, AT)).isInstanceOf(SpacesFieldInvalid.class);
    }

    @Test
    void anEventSeriesStartingInThePastIsRejected() {
        List<SeriesOccurrence> past = List.of(new SeriesOccurrence(new EventId(UUID.randomUUID()), NOW.toLocalDate()));

        assertThatThrownBy(() -> BookingRequest.forEventSeries(CREATOR, OWN, ROOM, past,
                new TimeSlot(LocalTime.of(9, 0), LocalTime.of(10, 0)), new Reason("Weekly word"), null, NOW, AT))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("START_NOT_IN_FUTURE"));
    }

    @ParameterizedTest
    @EnumSource(BookingRequestStatus.class)
    void transferChangesTheHolderInAnyStatusWithoutTouchingTheStatusOrTheHistory(BookingRequestStatus status) {
        BookingRequest request = BookingRequest.restore(new BookingRequestId(UUID.randomUUID()), ROOM, OWN, CREATOR,
                new Reason("Opening word"), null, FIRST, FIRST, SLOT, status,
                List.of(new Booking(new BookingId(UUID.randomUUID()), FIRST, SLOT,
                        BookingStatus.valueOf(status.name()))),
                List.of(new StatusChange(null, null, BookingRequestStatus.PENDING, CREATOR, AT)));
        int historySize = request.history().size();

        request.transferTo(OTHER, NOW);

        assertThat(request.communityId()).isEqualTo(OTHER);
        assertThat(request.status()).isEqualTo(status);
        assertThat(request.history()).hasSize(historySize);
    }

    @Test
    void transferIsRejectedOnceTheBookingHasStarted() {
        BookingRequest request = series(1);
        LocalDateTime afterStart = FIRST.atTime(18, 0);

        assertThatThrownBy(() -> request.transferTo(OTHER, afterStart)).isInstanceOf(BookingAlreadyStarted.class);
        assertThat(request.communityId()).isEqualTo(OWN);
    }

    @Test
    void cancellingOnBehalfOfTheEventCancelsEveryBookingThatHasNotStarted() {
        BookingRequest request = series(3);

        request.cancelOnBehalfOfEvent(CREATOR, NOW, AT);

        assertThat(request.status()).isEqualTo(BookingRequestStatus.CANCELLED);
        assertThat(request.bookings()).allSatisfy(booking -> assertThat(booking.status())
                .isEqualTo(BookingStatus.CANCELLED));
        assertThat(request.history()).last().satisfies(change -> {
            assertThat(change.to()).isEqualTo(BookingRequestStatus.CANCELLED);
            assertThat(change.changedBy()).isEqualTo(CREATOR);
        });
    }

    @Test
    void cancellingOnBehalfOfTheEventNeedsNoActorPolicy() {
        BookingRequest request = series(1);

        request.cancelOnBehalfOfEvent(new UserId(UUID.randomUUID()), NOW, AT);

        assertThat(request.status()).isEqualTo(BookingRequestStatus.CANCELLED);
    }

    @Test
    void cancellingOnBehalfOfTheEventKeepsTheOccurrencesThatHaveStarted() {
        LocalDate started = NOW.toLocalDate();
        Booking past = new Booking(new BookingId(UUID.randomUUID()), started, new TimeSlot(LocalTime.of(8, 0),
                LocalTime.of(9, 0)), BookingStatus.APPROVED);
        Booking future = new Booking(new BookingId(UUID.randomUUID()), FIRST, SLOT, BookingStatus.APPROVED);
        BookingRequest request = BookingRequest.restore(new BookingRequestId(UUID.randomUUID()), ROOM, OWN, CREATOR,
                new Reason("Weekly word"), null, started, FIRST, SLOT, BookingRequestStatus.APPROVED,
                List.of(past, future), List.of());

        request.cancelOnBehalfOfEvent(CREATOR, NOW, AT);

        assertThat(request.bookings()).extracting(Booking::status)
                .containsExactly(BookingStatus.APPROVED, BookingStatus.CANCELLED);
    }

    @Test
    void cancellingOnBehalfOfTheEventFailsWhenEverythingHasStarted() {
        Booking past = new Booking(new BookingId(UUID.randomUUID()), NOW.toLocalDate(),
                new TimeSlot(LocalTime.of(8, 0), LocalTime.of(9, 0)), BookingStatus.APPROVED);
        BookingRequest request = BookingRequest.restore(new BookingRequestId(UUID.randomUUID()), ROOM, OWN, CREATOR,
                new Reason("Opening word"), null, NOW.toLocalDate(), NOW.toLocalDate(), SLOT,
                BookingRequestStatus.APPROVED, List.of(past), List.of());

        assertThatThrownBy(() -> request.cancelOnBehalfOfEvent(CREATOR, NOW, AT))
                .isInstanceOf(BookingAlreadyStarted.class);
    }

    @Test
    void cancellingOnBehalfOfTheEventFailsForAnInactiveRequest() {
        BookingRequest request = series(1);
        request.cancelOnBehalfOfEvent(CREATOR, NOW, AT);

        assertThatThrownBy(() -> request.cancelOnBehalfOfEvent(CREATOR, NOW, AT))
                .isInstanceOf(BookingRequestNotActive.class);
    }

    @Test
    void cancellingOneOccurrenceOnBehalfOfTheEventLeavesTheOthers() {
        BookingRequest request = series(3);
        BookingId target = request.bookings().get(1).id();

        request.cancelBookingOnBehalfOfEvent(CREATOR, target, NOW, AT);

        assertThat(request.bookings()).extracting(Booking::status).containsExactly(BookingStatus.PENDING,
                BookingStatus.CANCELLED, BookingStatus.PENDING);
        assertThat(request.status()).isEqualTo(BookingRequestStatus.PENDING);
    }

    @Test
    void cancellingTheLastOccurrenceOnBehalfOfTheEventCancelsTheRequest() {
        BookingRequest request = series(1);

        request.cancelBookingOnBehalfOfEvent(CREATOR, request.bookings().get(0).id(), NOW, AT);

        assertThat(request.status()).isEqualTo(BookingRequestStatus.CANCELLED);
    }

    @Test
    void resolvingARequestKeepsTheEventOfEachBooking() {
        BookingRequest request = series(2);
        List<EventId> events = request.bookings().stream().map(Booking::eventId).toList();

        request.approve(actor(ActorRole.ADMINISTRATOR, OTHER), NOW, AT);

        assertThat(request.bookings()).extracting(Booking::eventId).containsExactlyElementsOf(events);
        assertThat(request.bookings()).extracting(Booking::status)
                .containsOnly(BookingStatus.APPROVED);
    }

    @Test
    void aBookingWithoutEventHasNoEventId() {
        Booking booking = new Booking(new BookingId(UUID.randomUUID()), FIRST, SLOT, BookingStatus.PENDING);

        assertThat(booking.eventId()).isNull();
    }
}
