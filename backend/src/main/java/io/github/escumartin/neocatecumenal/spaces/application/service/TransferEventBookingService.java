package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.TransferEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingAlreadyStarted;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class TransferEventBookingService implements TransferEventBooking {

    private static final Logger log = LoggerFactory.getLogger(TransferEventBookingService.class);

    private final BookingRequestRepository requests;
    private final VenueBookingRepository venueBookings;
    private final Clock clock;

    public TransferEventBookingService(BookingRequestRepository requests, VenueBookingRepository venueBookings,
            Clock clock) {
        this.requests = requests;
        this.venueBookings = venueBookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TransferOutcome transfer(EventBookingRef ref, UUID newCommunityId) {
        CommunityId community = new CommunityId(newCommunityId);
        try {
            switch (ref) {
                case RoomBookingRef room -> requests.findById(new BookingRequestId(room.bookingRequestId()))
                        .ifPresent(request -> {
                            request.transferTo(community, LocalDateTime.now(clock));
                            requests.save(request);
                            log.atInfo().addKeyValue("bookingRequestId", request.id().value())
                                    .log("Titular de la solicitud de salón cambiada");
                        });
                case VenueBookingRef venue -> venueBookings.findById(new VenueBookingId(venue.venueBookingId()))
                        .ifPresent(booking -> {
                            booking.transferTo(community, LocalDateTime.now(clock));
                            venueBookings.save(booking);
                            log.atInfo().addKeyValue("venueBookingId", booking.id().value())
                                    .log("Titular de la reserva de lugar cambiada");
                        });
            }
        } catch (BookingAlreadyStarted started) {
            log.atInfo().log("Cambio de titular rechazado: la reserva ya ha empezado");
            return TransferOutcome.ALREADY_STARTED;
        }
        return TransferOutcome.TRANSFERRED;
    }
}
