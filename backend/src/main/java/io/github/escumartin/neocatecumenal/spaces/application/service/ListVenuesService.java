package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.application.port.in.ListVenues;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

public class ListVenuesService implements ListVenues {

    private final VenueRepository venues;

    public ListVenuesService(VenueRepository venues) {
        this.venues = venues;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Venue> list() {
        return venues.findAllActive();
    }
}
