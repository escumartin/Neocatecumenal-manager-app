package io.github.escumartin.neocatecumenal.agenda.domain;

import java.util.Optional;
import java.util.Set;

public record EventContentFields(Readings readings, ConvivenceBody body, Price price,
        Set<CommunityId> participants, CommunityId bookingCommunity) {

    private static final String READINGS = "readings";
    private static final String BODY = "body";
    private static final String PRICE = "price";
    private static final String PARTICIPANTS = "participantCommunityIds";
    private static final String BOOKING_COMMUNITY = "bookingCommunityId";

    public EventContentFields(Readings readings, ConvivenceBody body, Price price, Set<CommunityId> participants) {
        this(readings, body, price, participants, null);
    }

    public EventContent contentFor(EventType type, EventContent current) {
        return switch (type) {
            case WORD -> wordContent(current);
            case CONVIVENCE -> convivenceContent();
            case PASSAGE -> passageContent();
            case EUCHARIST -> throw new IllegalArgumentException("Unsupported type " + type);
        };
    }

    public Set<CommunityId> eucharistParticipants() {
        rejectPresent(READINGS, readings);
        rejectPresent(BODY, body);
        rejectPresent(PRICE, price);
        if (participants == null) {
            throw new AgendaFieldInvalid(PARTICIPANTS, "PARTICIPANTS_REQUIRED");
        }
        return participants;
    }

    public Optional<Readings> seriesReadings() {
        rejectPresent(BODY, body);
        rejectPresent(PRICE, price);
        rejectPresent(PARTICIPANTS, participants);
        rejectPresent(BOOKING_COMMUNITY, bookingCommunity);
        return Optional.ofNullable(readings);
    }

    private EventContent wordContent(EventContent current) {
        rejectPresent(BODY, body);
        rejectPresent(PRICE, price);
        rejectPresent(PARTICIPANTS, participants);
        rejectPresent(BOOKING_COMMUNITY, bookingCommunity);
        if (readings == null) {
            throw new AgendaFieldInvalid(READINGS, "REQUIRED");
        }
        SeriesId series = current instanceof WordContent word ? word.seriesId() : null;
        return new WordContent(readings, series);
    }

    private EventContent convivenceContent() {
        rejectPresent(READINGS, readings);
        rejectPresent(PARTICIPANTS, participants);
        rejectPresent(BOOKING_COMMUNITY, bookingCommunity);
        return ConvivenceContent.of(body, price);
    }

    private EventContent passageContent() {
        rejectPresent(READINGS, readings);
        rejectPresent(BODY, body);
        rejectPresent(PRICE, price);
        rejectPresent(PARTICIPANTS, participants);
        rejectPresent(BOOKING_COMMUNITY, bookingCommunity);
        return new PassageContent();
    }

    private static void rejectPresent(String field, Object value) {
        if (value != null) {
            throw new AgendaFieldInvalid(field, "FIELD_NOT_ALLOWED");
        }
    }
}
