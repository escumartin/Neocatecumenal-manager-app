package io.github.escumartin.neocatecumenal.agenda.domain;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

public final class Event {

    private final EventId id;
    private final EventType type;
    private CommunityId communityId;
    private EventTitle title;
    private EventSchedule schedule;
    private EventPlace place;
    private EventContent content;
    private EventBookingRef booking;
    private final UserId createdBy;
    private final Instant createdAt;
    private final long version;

    private Event(EventId id, EventType type, CommunityId communityId, EventTitle title, EventSchedule schedule,
            EventPlace place, EventContent content, EventBookingRef booking, UserId createdBy, Instant createdAt,
            long version) {
        this.id = Objects.requireNonNull(id);
        this.type = Objects.requireNonNull(type);
        this.communityId = Objects.requireNonNull(communityId);
        this.title = Objects.requireNonNull(title);
        this.schedule = Objects.requireNonNull(schedule);
        this.place = Objects.requireNonNull(place);
        this.content = Objects.requireNonNull(content);
        this.booking = booking;
        this.createdBy = createdBy;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.version = version;
    }

    public static Event create(EventId id, Actor actor, CommunityId actingCommunity, EventType type,
            EventTitle title, EventSchedule schedule, EventPlace place, EventContent content,
            EventBookingRef booking, LocalDateTime now, Instant at) {
        EventPolicy.requireCanCreate(actor, actingCommunity);
        EventTypeRules.of(type).validate(title, schedule, place, content);
        requireStartInFuture(schedule, now);
        CommunityId owner = content instanceof EucharistContent eucharist ? eucharist.holder() : actingCommunity;
        return new Event(id, type, owner, title, schedule, place, content, booking, actor.userId(), at, 0L);
    }

    public static Event restore(EventId id, EventType type, CommunityId communityId, EventTitle title,
            EventSchedule schedule, EventPlace place, EventContent content, EventBookingRef booking,
            UserId createdBy, Instant createdAt, long version) {
        return new Event(id, type, communityId, title, schedule, place, content, booking, createdBy, createdAt,
                version);
    }

    public static void requireStartInFuture(EventSchedule schedule, LocalDateTime now) {
        if (!schedule.start().isAfter(now)) {
            String field = schedule instanceof EventSchedule.FullDays ? "date" : "startTime";
            throw new AgendaFieldInvalid(field, "START_NOT_IN_FUTURE");
        }
    }

    public EditOutcome edit(Actor actor, EventTitle newTitle, EventSchedule newSchedule, EventPlace newPlace,
            EventContent newContent, LocalDateTime now) {
        EventPolicy.requireCanManage(actor, this);
        requireNotStarted(now);
        EventTypeRules.of(type).validate(newTitle, newSchedule, newPlace, newContent);
        boolean rescheduled = !schedule.equals(newSchedule) || !place.equals(newPlace);
        if (rescheduled) {
            if (isSeriesOccurrence()) {
                throw new SeriesScheduleLocked();
            }
            requireStartInFuture(newSchedule, now);
        }
        CommunityId previousOwner = communityId;
        this.title = newTitle;
        this.schedule = newSchedule;
        this.place = newPlace;
        this.content = newContent;
        if (newContent instanceof EucharistContent eucharist) {
            this.communityId = eucharist.holder();
        }
        if (rescheduled) {
            return new EditOutcome.Rescheduled(newSchedule, newPlace);
        }
        if (!previousOwner.equals(communityId)) {
            return new EditOutcome.HolderChanged(communityId);
        }
        return new EditOutcome.TextsOnly();
    }

    public void editTexts(Actor actor, EventTitle newTitle, Optional<Readings> newReadings, LocalDateTime now) {
        EventPolicy.requireCanManage(actor, this);
        requireNotStarted(now);
        if (!(content instanceof WordContent word)) {
            throw new AgendaFieldInvalid("readings", "FIELD_NOT_ALLOWED");
        }
        WordTitle.require(newTitle);
        this.title = newTitle;
        this.content = new WordContent(newReadings.orElse(word.readings()), word.seriesId());
    }

    public void requireDeletableBy(Actor actor) {
        EventPolicy.requireCanManage(actor, this);
    }

    public void attach(EventBookingRef newBooking) {
        this.booking = Objects.requireNonNull(newBooking);
    }

    public void detachBooking() {
        this.booking = null;
    }

    public boolean isSeriesOccurrence() {
        return seriesId().isPresent();
    }

    public Optional<SeriesId> seriesId() {
        return content instanceof WordContent word ? Optional.ofNullable(word.seriesId()) : Optional.empty();
    }

    public void requireSeriesScheduleUnchanged(SeriesScheduleClaim claim) {
        EventSchedule.SingleDay current = (EventSchedule.SingleDay) schedule;
        boolean dateChanged = claim.date() != null && !claim.date().equals(current.date());
        boolean startChanged = claim.startTime() != null && !claim.startTime().equals(current.slot().start());
        boolean endChanged = claim.endTime() != null && !claim.endTime().equals(current.slot().end());
        boolean placeChanged = claim.place() != null && !claim.place().equals(place);
        if (dateChanged || startChanged || endChanged || placeChanged) {
            throw new SeriesScheduleLocked();
        }
    }

    public boolean canManage(Actor actor) {
        return EventPolicy.canManage(actor, this);
    }

    private void requireNotStarted(LocalDateTime now) {
        if (!schedule.start().isAfter(now)) {
            throw new EventAlreadyStarted();
        }
    }

    public EventId id() {
        return id;
    }

    public EventType type() {
        return type;
    }

    public CommunityId communityId() {
        return communityId;
    }

    public EventTitle title() {
        return title;
    }

    public EventSchedule schedule() {
        return schedule;
    }

    public EventPlace place() {
        return place;
    }

    public EventContent content() {
        return content;
    }

    public Optional<EventBookingRef> booking() {
        return Optional.ofNullable(booking);
    }

    public Optional<UserId> createdBy() {
        return Optional.ofNullable(createdBy);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public long version() {
        return version;
    }

}
