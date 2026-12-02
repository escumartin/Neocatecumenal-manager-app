package io.github.escumartin.neocatecumenal.agenda.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

public sealed interface EventSchedule {

    LocalDateTime start();

    LocalDateTime end();

    LocalDate firstDate();

    LocalDate lastDate();

    record SingleDay(LocalDate date, TimeSlot slot) implements EventSchedule {

        public SingleDay {
            Objects.requireNonNull(date);
            Objects.requireNonNull(slot);
        }

        @Override
        public LocalDateTime start() {
            return date.atTime(slot.start());
        }

        @Override
        public LocalDateTime end() {
            return date.atTime(slot.end());
        }

        @Override
        public LocalDate firstDate() {
            return date;
        }

        @Override
        public LocalDate lastDate() {
            return date;
        }
    }

    record FullDays(LocalDate startDate, LocalDate endDate) implements EventSchedule {

        public FullDays {
            Objects.requireNonNull(startDate);
            Objects.requireNonNull(endDate);
            if (!endDate.isAfter(startDate)) {
                throw new AgendaFieldInvalid("endDate", "END_NOT_AFTER_START");
            }
        }

        @Override
        public LocalDateTime start() {
            return startDate.atStartOfDay();
        }

        @Override
        public LocalDateTime end() {
            return endDate.plusDays(1).atStartOfDay();
        }

        @Override
        public LocalDate firstDate() {
            return startDate;
        }

        @Override
        public LocalDate lastDate() {
            return endDate;
        }
    }
}
