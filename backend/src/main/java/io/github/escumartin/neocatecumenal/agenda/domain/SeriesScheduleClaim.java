package io.github.escumartin.neocatecumenal.agenda.domain;

import java.time.LocalDate;
import java.time.LocalTime;

public record SeriesScheduleClaim(LocalDate date, LocalTime startTime, LocalTime endTime, EventPlace place) {

    public static SeriesScheduleClaim none() {
        return new SeriesScheduleClaim(null, null, null, null);
    }
}
