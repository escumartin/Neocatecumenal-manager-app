package io.github.escumartin.neocatecumenal.agenda.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public record WeeklyRecurrence(LocalDate until) {

    private static final String FIELD = "recurrence.until";

    public WeeklyRecurrence {
        if (until == null) {
            throw new AgendaFieldInvalid(FIELD, "REQUIRED");
        }
    }

    public List<LocalDate> dates(LocalDate firstDate) {
        if (until.isBefore(firstDate)) {
            throw new AgendaFieldInvalid(FIELD, "RECURRENCE_UNTIL_BEFORE_DATE");
        }
        if (until.isAfter(firstDate.plusYears(1))) {
            throw new AgendaFieldInvalid(FIELD, "RECURRENCE_TOO_LONG");
        }
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate date = firstDate; !date.isAfter(until); date = date.plusWeeks(1)) {
            dates.add(date);
        }
        return List.copyOf(dates);
    }
}
