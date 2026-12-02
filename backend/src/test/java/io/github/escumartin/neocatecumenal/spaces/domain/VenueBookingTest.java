package io.github.escumartin.neocatecumenal.spaces.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VenueBookingTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 10, 0);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2030, 5, 19);
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());

    private static Venue activeVenue() {
        return Venue.restore(new VenueId(UUID.randomUUID()), VenueKind.HOTEL, new VenueName("Sea view"), true);
    }

    private static VenueBooking confirmed(LocalDate first, LocalDate last) {
        return VenueBooking.confirm(activeVenue(), OWN, new EventId(UUID.randomUUID()), first.atStartOfDay(), last,
                NOW);
    }

    private static VenueBooking confirmedStartingAt(LocalDateTime startsAt) {
        return VenueBooking.confirm(activeVenue(), OWN, new EventId(UUID.randomUUID()), startsAt,
                startsAt.toLocalDate(), NOW);
    }

    private static VenueBooking storedStartingAt(LocalDateTime startsAt) {
        return VenueBooking.restore(new VenueBookingId(UUID.randomUUID()), new VenueId(UUID.randomUUID()), OWN,
                new EventId(UUID.randomUUID()), startsAt, startsAt.toLocalDate(), VenueBookingStatus.CONFIRMED);
    }

    @Test
    void confirmsAnActiveVenueForFutureDays() {
        Venue venue = activeVenue();
        EventId event = new EventId(UUID.randomUUID());

        VenueBooking booking = VenueBooking.confirm(venue, OWN, event, SATURDAY.atStartOfDay(), SUNDAY, NOW);

        assertThat(booking.id()).isNotNull();
        assertThat(booking.venueId()).isEqualTo(venue.id());
        assertThat(booking.communityId()).isEqualTo(OWN);
        assertThat(booking.eventId()).isEqualTo(event);
        assertThat(booking.firstDate()).isEqualTo(SATURDAY);
        assertThat(booking.lastDate()).isEqualTo(SUNDAY);
        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void confirmsASingleDay() {
        VenueBooking booking = confirmed(SATURDAY, SATURDAY);

        assertThat(booking.firstDate()).isEqualTo(booking.lastDate());
    }

    @Test
    void refusesAnInactiveVenue() {
        Venue inactive = Venue.restore(new VenueId(UUID.randomUUID()), VenueKind.HOTEL, new VenueName("Sea view"),
                false);

        assertThatThrownBy(
                () -> VenueBooking.confirm(inactive, OWN, new EventId(UUID.randomUUID()), SATURDAY.atStartOfDay(), SUNDAY,
                        NOW))
                .isInstanceOf(VenueInactive.class);
    }

    @Test
    void refusesADayThatHasAlreadyStarted() {
        assertThatThrownBy(() -> confirmed(NOW.toLocalDate(), SUNDAY))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("START_NOT_IN_FUTURE"));
    }

    @Test
    void acceptsTheNextDayAtMidnight() {
        VenueBooking booking = confirmed(NOW.toLocalDate().plusDays(1), SUNDAY);

        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void confirmsAnEventStartingLaterTheSameDay() {
        VenueBooking booking = confirmedStartingAt(NOW.toLocalDate().atTime(20, 0));

        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
        assertThat(booking.firstDate()).isEqualTo(NOW.toLocalDate());
        assertThat(booking.startsAt()).isEqualTo(NOW.toLocalDate().atTime(20, 0));
    }

    @Test
    void refusesAnEventStartingRightNow() {
        assertThatThrownBy(() -> confirmedStartingAt(NOW)).isInstanceOfSatisfying(SpacesFieldInvalid.class,
                failure -> assertThat(failure.code()).isEqualTo("START_NOT_IN_FUTURE"));
    }

    @Test
    void cancelsABookingWhoseEventStartsLaterTheSameDay() {
        VenueBooking booking = storedStartingAt(NOW.toLocalDate().atTime(20, 0));

        booking.cancel(NOW);

        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void refusesToCancelABookingWhoseEventStartedEarlierTheSameDay() {
        VenueBooking booking = storedStartingAt(NOW.toLocalDate().atTime(9, 0));

        assertThatThrownBy(() -> booking.cancel(NOW)).isInstanceOf(BookingAlreadyStarted.class);
    }

    @Test
    void transfersABookingWhoseEventStartsLaterTheSameDay() {
        VenueBooking booking = storedStartingAt(NOW.toLocalDate().atTime(20, 0));

        booking.transferTo(OTHER, NOW);

        assertThat(booking.communityId()).isEqualTo(OTHER);
    }

    @Test
    void refusesToTransferABookingWhoseEventHasStarted() {
        VenueBooking booking = storedStartingAt(NOW.toLocalDate().atTime(9, 0));

        assertThatThrownBy(() -> booking.transferTo(OTHER, NOW)).isInstanceOf(BookingAlreadyStarted.class);
        assertThat(booking.communityId()).isEqualTo(OWN);
    }

    @Test
    void refusesALastDateBeforeTheFirstDate() {
        assertThatThrownBy(() -> confirmed(SUNDAY, SATURDAY))
                .isInstanceOfSatisfying(SpacesFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("END_NOT_AFTER_START"));
    }

    @Test
    void cancelsABookingThatHasNotStarted() {
        VenueBooking booking = confirmed(SATURDAY, SUNDAY);

        booking.cancel(NOW);

        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void refusesToCancelABookingThatHasStarted() {
        VenueBooking booking = VenueBooking.restore(new VenueBookingId(UUID.randomUUID()),
                new VenueId(UUID.randomUUID()), OWN, new EventId(UUID.randomUUID()), NOW.toLocalDate().atStartOfDay(), SUNDAY,
                VenueBookingStatus.CONFIRMED);

        assertThatThrownBy(() -> booking.cancel(NOW)).isInstanceOf(BookingAlreadyStarted.class);
        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void refusesToCancelACancelledBooking() {
        VenueBooking booking = confirmed(SATURDAY, SUNDAY);
        booking.cancel(NOW);

        assertThatThrownBy(() -> booking.cancel(NOW)).isInstanceOf(BookingRequestNotActive.class);
    }

    @Test
    void transfersAConfirmedBookingKeepingItsState() {
        VenueBooking booking = confirmed(SATURDAY, SUNDAY);

        booking.transferTo(OTHER, NOW);

        assertThat(booking.communityId()).isEqualTo(OTHER);
        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void transfersACancelledBookingKeepingItsState() {
        VenueBooking booking = confirmed(SATURDAY, SUNDAY);
        booking.cancel(NOW);

        booking.transferTo(OTHER, NOW);

        assertThat(booking.communityId()).isEqualTo(OTHER);
        assertThat(booking.status()).isEqualTo(VenueBookingStatus.CANCELLED);
    }

    @Test
    void overlapsWhenOneIsInsideTheOther() {
        assertThat(confirmed(SATURDAY, SATURDAY.plusDays(3)).overlaps(confirmed(SATURDAY.plusDays(1), SATURDAY.plusDays(2))))
                .isTrue();
    }

    @Test
    void overlapsWhenTheEndFallsInsideTheOther() {
        assertThat(confirmed(SATURDAY, SUNDAY).overlaps(confirmed(SUNDAY, SUNDAY.plusDays(2)))).isTrue();
    }

    @Test
    void overlapsWhenOneEnvelopsTheOther() {
        assertThat(confirmed(SATURDAY.plusDays(1), SATURDAY.plusDays(2)).overlaps(confirmed(SATURDAY, SATURDAY.plusDays(5))))
                .isTrue();
    }

    @Test
    void overlapsOnTheSameSingleDay() {
        assertThat(confirmed(SATURDAY, SATURDAY).overlaps(confirmed(SATURDAY, SATURDAY))).isTrue();
    }

    @Test
    void doesNotOverlapWhenOneEndsTheDayBeforeTheOtherStarts() {
        assertThat(confirmed(SATURDAY, SUNDAY).overlaps(confirmed(SUNDAY.plusDays(1), SUNDAY.plusDays(3)))).isFalse();
        assertThat(confirmed(SUNDAY.plusDays(1), SUNDAY.plusDays(3)).overlaps(confirmed(SATURDAY, SUNDAY))).isFalse();
    }
}
