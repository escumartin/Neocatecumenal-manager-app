package io.github.escumartin.neocatecumenal.spaces.domain;

public class VenueHasActiveBookings extends RuntimeException {

    private final int count;

    public VenueHasActiveBookings(int count) {
        this.count = count;
    }

    public int count() {
        return count;
    }
}
