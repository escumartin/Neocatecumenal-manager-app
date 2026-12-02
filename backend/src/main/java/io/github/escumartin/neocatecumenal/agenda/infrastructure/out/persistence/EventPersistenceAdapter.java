package io.github.escumartin.neocatecumenal.agenda.infrastructure.out.persistence;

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
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef.RoomBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef.VenueBookingRef;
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
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class EventPersistenceAdapter implements EventRepository {

    private static final UUID NO_EVENT = new UUID(0L, 0L);

    private final EventSpringDataRepository repository;

    EventPersistenceAdapter(EventSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Event save(Event event) {
        EventEntity entity = repository.findById(event.id().value()).orElseGet(EventEntity::new);
        if (entity.version != null && entity.version != event.version()) {
            throw new ConcurrentModification();
        }
        copy(event, entity);
        try {
            return toDomain(repository.saveAndFlush(entity));
        } catch (OptimisticLockingFailureException failure) {
            throw new ConcurrentModification();
        }
    }

    @Override
    @Transactional
    public List<Event> saveAll(Collection<Event> events) {
        return events.stream().map(this::save).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Event> findById(EventId id) {
        return repository.findById(id.value()).map(EventPersistenceAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Event> findFutureInSeries(SeriesId seriesId, LocalDateTime now) {
        return repository.findFutureInSeries(seriesId.value(), now).stream().map(EventPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EventPage findUpcoming(CommunityId communityId, LocalDateTime now, int page, int size) {
        Page<EventEntity> found = repository.findUpcoming(communityId.value(), now, PageRequest.of(page, size));
        return new EventPage(found.getContent().stream().map(EventPersistenceAdapter::toDomain).toList(), page, size,
                found.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EventId> findConvivenceInMonth(CommunityId communityId, YearMonth month,
            Optional<EventId> excludedId) {
        return repository.findConvivenceIds(communityId.value(), month.atDay(1), month.plusMonths(1).atDay(1),
                excludedId.map(EventId::value).orElse(NO_EVENT)).stream().findFirst().map(EventId::new);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByCommunityOrParticipant(CommunityId communityId) {
        return repository.existsByCommunityOrParticipant(communityId.value());
    }

    @Override
    @Transactional
    public void delete(Event event) {
        repository.deleteById(event.id().value());
        repository.flush();
    }

    @Override
    @Transactional
    public void deleteAll(Collection<Event> events) {
        repository.deleteAllById(events.stream().map(event -> event.id().value()).collect(Collectors.toSet()));
        repository.flush();
    }

    @Override
    @Transactional
    public int anonymize(UserId userId) {
        return repository.clearCreator(userId.value());
    }

    @Override
    @Transactional
    public int deleteEndedBefore(LocalDate date) {
        return repository.deleteEndedBefore(date);
    }

    private static void copy(Event event, EventEntity entity) {
        entity.id = event.id().value();
        entity.communityId = event.communityId().value();
        entity.type = event.type();
        entity.title = event.title().value();
        copySchedule(event.schedule(), entity);
        copyPlace(event.place(), entity);
        copyBooking(event.booking().orElse(null), entity);
        copyContent(event.content(), entity);
        entity.createdBy = event.createdBy().map(UserId::value).orElse(null);
        entity.createdAt = event.createdAt();
    }

    private static void copySchedule(EventSchedule schedule, EventEntity entity) {
        switch (schedule) {
            case EventSchedule.SingleDay single -> {
                entity.eventDate = single.date();
                entity.endDate = null;
                entity.startTime = single.slot().start();
                entity.endTime = single.slot().end();
            }
            case EventSchedule.FullDays days -> {
                entity.eventDate = days.startDate();
                entity.endDate = days.endDate();
                entity.startTime = null;
                entity.endTime = null;
            }
        }
    }

    private static void copyPlace(EventPlace place, EventEntity entity) {
        entity.roomId = null;
        entity.venueId = null;
        entity.venueKind = null;
        switch (place) {
            case EventPlace.RoomPlace room -> entity.roomId = room.roomId().value();
            case EventPlace.VenuePlace venue -> {
                entity.venueId = venue.venueId().value();
                entity.venueKind = venue.kind();
            }
            case EventPlace.NoPlace none -> {
            }
        }
    }

    private static void copyBooking(EventBookingRef booking, EventEntity entity) {
        entity.bookingRequestId = null;
        entity.bookingId = null;
        entity.venueBookingId = null;
        switch (booking) {
            case RoomBookingRef room -> {
                entity.bookingRequestId = room.bookingRequestId().value();
                entity.bookingId = room.occurrence().map(BookingId::value).orElse(null);
            }
            case VenueBookingRef venue -> entity.venueBookingId = venue.venueBookingId().value();
            case null -> {
            }
        }
    }

    private static void copyContent(EventContent content, EventEntity entity) {
        entity.readings = null;
        entity.seriesId = null;
        entity.body = null;
        entity.price = null;
        entity.participants.clear();
        switch (content) {
            case WordContent word -> {
                entity.readings = word.readings() == null ? null : word.readings().value();
                entity.seriesId = word.seriesId() == null ? null : word.seriesId().value();
            }
            case ConvivenceContent convivence -> {
                entity.body = convivence.body() == null ? null : convivence.body().value();
                entity.price = convivence.price() == null ? null : convivence.price().euros();
            }
            case EucharistContent eucharist -> eucharist.participants()
                    .forEach(participant -> entity.participants.add(participant.value()));
            case PassageContent passage -> {
            }
        }
    }

    private static Event toDomain(EventEntity entity) {
        return Event.restore(new EventId(entity.id), entity.type, new CommunityId(entity.communityId),
                new EventTitle(entity.title), scheduleOf(entity), placeOf(entity), contentOf(entity), bookingOf(entity),
                entity.createdBy == null ? null : new UserId(entity.createdBy), entity.createdAt, entity.version);
    }

    private static EventSchedule scheduleOf(EventEntity entity) {
        if (entity.endDate != null) {
            return new EventSchedule.FullDays(entity.eventDate, entity.endDate);
        }
        return new EventSchedule.SingleDay(entity.eventDate, new TimeSlot(entity.startTime, entity.endTime));
    }

    private static EventPlace placeOf(EventEntity entity) {
        if (entity.roomId != null) {
            return new EventPlace.RoomPlace(new RoomId(entity.roomId));
        }
        if (entity.venueId != null) {
            return new EventPlace.VenuePlace(new VenueId(entity.venueId), entity.venueKind);
        }
        return new EventPlace.NoPlace();
    }

    private static EventBookingRef bookingOf(EventEntity entity) {
        if (entity.bookingRequestId != null) {
            return new RoomBookingRef(new BookingRequestId(entity.bookingRequestId),
                    Optional.ofNullable(entity.bookingId).map(BookingId::new));
        }
        if (entity.venueBookingId != null) {
            return new VenueBookingRef(new VenueBookingId(entity.venueBookingId));
        }
        return null;
    }

    private static EventContent contentOf(EventEntity entity) {
        return switch (entity.type) {
            case WORD -> new WordContent(entity.readings == null ? null : new Readings(entity.readings),
                    entity.seriesId == null ? null : new SeriesId(entity.seriesId));
            case CONVIVENCE -> ConvivenceContent.restore(entity.body == null ? null : new ConvivenceBody(entity.body),
                    entity.price == null ? null : new Price(entity.price));
            case EUCHARIST -> {
                Set<CommunityId> participants = entity.participants.stream().map(CommunityId::new)
                        .collect(Collectors.toCollection(HashSet::new));
                yield EucharistContent.restore(participants, new CommunityId(entity.communityId));
            }
            case PASSAGE -> new PassageContent();
        };
    }
}
