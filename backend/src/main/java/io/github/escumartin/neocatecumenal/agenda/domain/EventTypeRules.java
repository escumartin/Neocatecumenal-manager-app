package io.github.escumartin.neocatecumenal.agenda.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumSet;
import java.util.Set;

public sealed interface EventTypeRules {

    void validate(EventTitle title, EventSchedule schedule, EventPlace place, EventContent content);

    static EventTypeRules of(EventType type) {
        return switch (type) {
            case EUCHARIST -> new EucharistRules();
            case WORD -> new WordRules();
            case CONVIVENCE -> new ConvivenceRules();
            case PASSAGE -> new PassageRules();
        };
    }

    record EucharistRules() implements EventTypeRules {

        @Override
        public void validate(EventTitle title, EventSchedule schedule, EventPlace place, EventContent content) {
            Rules.singleDayOn(schedule, EnumSet.of(DayOfWeek.SATURDAY));
            if (!(content instanceof EucharistContent)) {
                Rules.wrongContent(content, "participantCommunityIds");
            }
        }
    }

    record WordRules() implements EventTypeRules {

        @Override
        public void validate(EventTitle title, EventSchedule schedule, EventPlace place, EventContent content) {
            WordTitle.require(title);
            Rules.singleDayOn(schedule, EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
            Rules.requireRoom(place);
            if (content instanceof WordContent word) {
                if (word.readings() == null) {
                    throw new AgendaFieldInvalid("readings", "REQUIRED");
                }
            } else {
                Rules.wrongContent(content, "readings");
            }
        }
    }

    record ConvivenceRules() implements EventTypeRules {

        @Override
        public void validate(EventTitle title, EventSchedule schedule, EventPlace place, EventContent content) {
            switch (schedule) {
                case EventSchedule.SingleDay single -> Rules.singleDayOn(single, EnumSet.of(DayOfWeek.SUNDAY));
                case EventSchedule.FullDays days -> {
                    Rules.weekend(days, EnumSet.of(DayOfWeek.SATURDAY));
                    Rules.requireVenue(place, EnumSet.of(VenueKind.HOTEL, VenueKind.RESTAURANT));
                }
            }
            if (content instanceof ConvivenceContent convivence) {
                if (convivence.body() == null) {
                    throw new AgendaFieldInvalid("body", "REQUIRED");
                }
                if (convivence.price() == null) {
                    throw new AgendaFieldInvalid("price", "REQUIRED");
                }
            } else {
                Rules.wrongContent(content, "body");
            }
        }
    }

    record PassageRules() implements EventTypeRules {

        @Override
        public void validate(EventTitle title, EventSchedule schedule, EventPlace place, EventContent content) {
            switch (schedule) {
                case EventSchedule.SingleDay single -> throw new AgendaFieldInvalid("startTime", "FIELD_NOT_ALLOWED");
                case EventSchedule.FullDays days ->
                        Rules.weekend(days, EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY));
            }
            Rules.requireVenue(place, EnumSet.of(VenueKind.HOTEL));
            if (!(content instanceof PassageContent)) {
                Rules.wrongContent(content, null);
            }
        }
    }

    final class Rules {

        private Rules() {
        }

        static void singleDayOn(EventSchedule schedule, Set<DayOfWeek> allowed) {
            switch (schedule) {
                case EventSchedule.SingleDay single -> {
                    if (!allowed.contains(single.date().getDayOfWeek())) {
                        throw new AgendaFieldInvalid("date", "DAY_NOT_ALLOWED");
                    }
                }
                case EventSchedule.FullDays days -> throw new AgendaFieldInvalid("endDate", "FIELD_NOT_ALLOWED");
            }
        }

        static void weekend(EventSchedule.FullDays days, Set<DayOfWeek> startDays) {
            if (!startDays.contains(days.startDate().getDayOfWeek())) {
                throw new AgendaFieldInvalid("date", "DAY_NOT_ALLOWED");
            }
            LocalDate followingSunday = days.startDate().with(TemporalAdjusters.next(DayOfWeek.SUNDAY));
            if (!days.endDate().equals(followingSunday)) {
                throw new AgendaFieldInvalid("endDate", "DAY_NOT_ALLOWED");
            }
        }

        static void requireRoom(EventPlace place) {
            switch (place) {
                case EventPlace.NoPlace none -> throw new AgendaFieldInvalid("place", "PLACE_REQUIRED");
                case EventPlace.VenuePlace venue -> throw new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
                case EventPlace.RoomPlace room -> {
                }
            }
        }

        static void requireVenue(EventPlace place, Set<VenueKind> allowed) {
            switch (place) {
                case EventPlace.NoPlace none -> throw new AgendaFieldInvalid("place", "PLACE_REQUIRED");
                case EventPlace.RoomPlace room -> throw new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
                case EventPlace.VenuePlace venue -> {
                    if (!allowed.contains(venue.kind())) {
                        throw new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
                    }
                }
            }
        }

        static void wrongContent(EventContent content, String expectedField) {
            if (content instanceof PassageContent) {
                throw new AgendaFieldInvalid(expectedField, "REQUIRED");
            }
            String field = switch (content) {
                case WordContent word -> "readings";
                case ConvivenceContent convivence -> "body";
                case EucharistContent eucharist -> "participantCommunityIds";
                case PassageContent passage -> "type";
            };
            throw new AgendaFieldInvalid(field, "FIELD_NOT_ALLOWED");
        }
    }
}
