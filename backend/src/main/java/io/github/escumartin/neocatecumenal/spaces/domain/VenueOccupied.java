package io.github.escumartin.neocatecumenal.spaces.domain;

import java.time.LocalDate;
import java.util.List;

public class VenueOccupied extends RuntimeException {

    private final List<LocalDate> dates;

    public VenueOccupied(List<LocalDate> dates) {
        this.dates = List.copyOf(dates);
    }

    public List<LocalDate> dates() {
        return dates;
    }
}
