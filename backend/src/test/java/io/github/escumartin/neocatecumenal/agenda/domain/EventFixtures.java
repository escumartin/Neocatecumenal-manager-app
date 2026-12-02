package io.github.escumartin.neocatecumenal.agenda.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

public final class EventFixtures {

    private EventFixtures() {
    }

    public static Event roomEvent(EventType type, CommunityId community, LocalDate date, LocalTime start,
            LocalTime end, BookingRequestId request, UserId createdBy, Instant createdAt) {
        EventContent content = switch (type) {
            case WORD -> new WordContent(new Readings("Psalm 1"), null);
            case CONVIVENCE -> ConvivenceContent.of(new ConvivenceBody("Bring food"), new Price(java.math.BigDecimal.TEN));
            case EUCHARIST -> new EucharistContent(java.util.Set.of(community), community);
            case PASSAGE -> new PassageContent();
        };
        return Event.restore(new EventId(UUID.randomUUID()), type, community, new EventTitle("Opening word"),
                new EventSchedule.SingleDay(date, new TimeSlot(start, end)),
                new EventPlace.RoomPlace(new RoomId(UUID.randomUUID())), content,
                new EventBookingRef.RoomBookingRef(request, Optional.empty()), createdBy, createdAt, 0L);
    }

    public static Event wordOn(LocalDate date, UserId createdBy, Instant createdAt) {
        return roomEvent(EventType.WORD, new CommunityId(UUID.randomUUID()), date, LocalTime.of(18, 0),
                LocalTime.of(20, 0), new BookingRequestId(UUID.randomUUID()), createdBy, createdAt);
    }
}
