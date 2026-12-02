package io.github.escumartin.neocatecumenal.agenda.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTextsCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventBookingInfo;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetailsPage;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.Price;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleClaim;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.WeeklyRecurrence;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import io.github.escumartin.neocatecumenal.generated.model.CreateEvent;
import io.github.escumartin.neocatecumenal.generated.model.EditScope;
import io.github.escumartin.neocatecumenal.generated.model.Event;
import io.github.escumartin.neocatecumenal.generated.model.EventBookingStatus;
import io.github.escumartin.neocatecumenal.generated.model.EventPage;
import io.github.escumartin.neocatecumenal.generated.model.EventType;
import io.github.escumartin.neocatecumenal.generated.model.UpdateEvent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

final class EventsMapper {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private EventsMapper() {
    }

    static EventTitle toTitle(String title) {
        return new EventTitle(title);
    }

    static io.github.escumartin.neocatecumenal.agenda.domain.EventType toType(EventType type) {
        return io.github.escumartin.neocatecumenal.agenda.domain.EventType.valueOf(type.getValue());
    }

    static io.github.escumartin.neocatecumenal.agenda.domain.EditScope toScope(EditScope scope) {
        return scope == null ? io.github.escumartin.neocatecumenal.agenda.domain.EditScope.OCCURRENCE
                : io.github.escumartin.neocatecumenal.agenda.domain.EditScope.valueOf(scope.getValue());
    }

    static Optional<WeeklyRecurrence> toRecurrence(CreateEvent body) {
        return Optional.ofNullable(body.getRecurrence()).map(recurrence -> new WeeklyRecurrence(recurrence.getUntil()));
    }

    static EventSchedule toSchedule(CreateEvent body) {
        boolean singleDayOnly = body.getType() == EventType.EUCHARIST || body.getType() == EventType.WORD;
        return schedule(singleDayOnly, body.getDate(), body.getEndDate(), body.getStartTime(), body.getEndTime());
    }

    static EventSchedule toSchedule(UpdateEvent body) {
        return schedule(true, body.getDate(), body.getEndDate(), body.getStartTime(), body.getEndTime());
    }

    static String timeFieldWithEndDate(UpdateEvent body) {
        if (body.getEndDate() == null) {
            return null;
        }
        if (body.getStartTime() != null) {
            return "startTime";
        }
        return body.getEndTime() != null ? "endTime" : null;
    }

    static EditSeriesTextsCommand toSeriesCommand(UpdateEvent body) {
        if (body.getEndDate() != null) {
            throw new AgendaFieldInvalid("endDate", "FIELD_NOT_ALLOWED");
        }
        EventPlace place = toPlace(body);
        return new EditSeriesTextsCommand(body.getVersion(), toTitle(body.getTitle()), toContentFields(body),
                new SeriesScheduleClaim(body.getDate(), toTime(body.getStartTime()), toTime(body.getEndTime()),
                        place instanceof EventPlace.NoPlace ? null : place));
    }

    private static LocalTime toTime(String time) {
        return time == null ? null : LocalTime.parse(time);
    }

    static EventPlace toPlace(CreateEvent body) {
        return place(body.getRoomId(), body.getVenueId());
    }

    static EventPlace toPlace(UpdateEvent body) {
        return place(body.getRoomId(), body.getVenueId());
    }

    static EventContentFields toContentFields(CreateEvent body) {
        return fields(body.getReadings(), body.getBody(), body.getPrice(), body.getParticipantCommunityIds(),
                body.getBookingCommunityId());
    }

    static EventContentFields toContentFields(UpdateEvent body) {
        return fields(body.getReadings(), body.getBody(), body.getPrice(), body.getParticipantCommunityIds(), null);
    }

    static EventPage toPageResponse(EventDetailsPage page) {
        return new EventPage(page.items().stream().map(EventsMapper::toResponse).toList(), page.page(), page.size(),
                Math.toIntExact(page.total()));
    }

    static Event toResponse(EventDetails details) {
        var event = details.event();
        var response = new Event(event.id().value(), EventType.fromValue(event.type().name()), event.title().value(),
                event.communityId().value(), participantsOf(event), event.schedule().firstDate(), event.version(),
                details.canManage());
        switch (event.schedule()) {
            case EventSchedule.SingleDay day -> {
                response.setStartTime(time(day.slot().start()));
                response.setEndTime(time(day.slot().end()));
            }
            case EventSchedule.FullDays days -> response.setEndDate(days.endDate());
        }
        if (event.place() instanceof EventPlace.RoomPlace room) {
            response.setRoomId(room.roomId().value());
        }
        switch (event.content()) {
            case WordContent word -> {
                response.setReadings(word.readings() == null ? null : word.readings().value());
                response.setSeriesId(word.seriesId() == null ? null : word.seriesId().value());
            }
            case ConvivenceContent convivence -> {
                response.setBody(convivence.body() == null ? null : convivence.body().value());
                response.setPrice(convivence.price() == null ? null
                        : convivence.price().euros().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
            }
            default -> {
            }
        }
        event.booking().filter(EventBookingRef.RoomBookingRef.class::isInstance)
                .ifPresent(ref -> response.setBookingRequestId(((EventBookingRef.RoomBookingRef) ref)
                        .bookingRequestId().value()));
        details.booking().ifPresent(info -> applyBooking(response, info));
        return response;
    }

    private static void applyBooking(Event response, EventBookingInfo info) {
        response.setBookingStatus(EventBookingStatus.fromValue(info.status().name()));
        response.setBookingRejectionReason(info.rejectionReason().orElse(null));
        response.setBookingCommunityId(info.holder().value());
        response.setPlace(new io.github.escumartin.neocatecumenal.generated.model.EventPlace(
                io.github.escumartin.neocatecumenal.generated.model.PlaceKind.fromValue(info.placeKind().name()),
                info.placeId(), info.placeName()));
    }

    private static List<UUID> participantsOf(io.github.escumartin.neocatecumenal.agenda.domain.Event event) {
        Set<CommunityId> participants = event.content() instanceof EucharistContent eucharist
                ? eucharist.participants() : Set.of(event.communityId());
        return participants.stream().map(CommunityId::value).sorted(Comparator.comparing(UUID::toString)).toList();
    }

    private static EventSchedule schedule(boolean singleDayOnly, LocalDate date, LocalDate endDate,
            String startTime, String endTime) {
        if (date == null) {
            throw new AgendaFieldInvalid("date", "REQUIRED");
        }
        if (endDate != null) {
            if (startTime != null && !singleDayOnly) {
                throw new AgendaFieldInvalid("startTime", "FIELD_NOT_ALLOWED");
            }
            if (endTime != null && !singleDayOnly) {
                throw new AgendaFieldInvalid("endTime", "FIELD_NOT_ALLOWED");
            }
            return new EventSchedule.FullDays(date, endDate);
        }
        if (startTime == null) {
            throw new AgendaFieldInvalid("startTime", "REQUIRED");
        }
        if (endTime == null) {
            throw new AgendaFieldInvalid("endTime", "REQUIRED");
        }
        return new EventSchedule.SingleDay(date, new TimeSlot(LocalTime.parse(startTime), LocalTime.parse(endTime)));
    }

    private static EventPlace place(UUID roomId, UUID venueId) {
        if (roomId != null && venueId != null) {
            throw new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
        }
        if (venueId != null) {
            return new EventPlace.VenuePlace(new VenueId(venueId), null);
        }
        return roomId == null ? new EventPlace.NoPlace() : new EventPlace.RoomPlace(new RoomId(roomId));
    }

    private static EventContentFields fields(String readings, String body, String price, List<UUID> participants,
            UUID bookingCommunity) {
        return new EventContentFields(readings == null ? null : new Readings(readings),
                body == null ? null : new ConvivenceBody(body),
                price == null ? null : new Price(new BigDecimal(price)),
                participants == null || participants.isEmpty() ? null : participantIds(participants),
                bookingCommunity == null ? null : new CommunityId(bookingCommunity));
    }

    private static Set<CommunityId> participantIds(List<UUID> participants) {
        if (participants.contains(null)) {
            throw new AgendaFieldInvalid("participantCommunityIds", "INVALID_FORMAT");
        }
        return participants.stream().map(CommunityId::new).collect(Collectors.toSet());
    }

    private static String time(LocalTime time) {
        return TIME.format(time);
    }
}
