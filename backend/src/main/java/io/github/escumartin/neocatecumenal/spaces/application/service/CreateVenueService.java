package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.application.port.in.CreateVenue;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNameTaken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class CreateVenueService implements CreateVenue {

    private static final Logger log = LoggerFactory.getLogger(CreateVenueService.class);

    private final VenueRepository venues;

    public CreateVenueService(VenueRepository venues) {
        this.venues = venues;
    }

    @Override
    @Transactional
    public Venue create(Actor actor, VenueKind kind, VenueName name) {
        Venue venue = Venue.create(actor, kind, name);
        if (venues.existsActiveByKindAndName(kind, name)) {
            throw new VenueNameTaken();
        }
        Venue saved = venues.save(venue);
        log.atInfo().addKeyValue("venueId", saved.id().value()).addKeyValue("kind", kind)
                .log("Lugar creado");
        return saved;
    }
}
