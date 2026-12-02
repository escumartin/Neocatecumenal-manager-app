package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.application.port.in.RenameVenue;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomPolicy;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNameTaken;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNotFound;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class RenameVenueService implements RenameVenue {

    private static final Logger log = LoggerFactory.getLogger(RenameVenueService.class);

    private final VenueRepository venues;

    public RenameVenueService(VenueRepository venues) {
        this.venues = venues;
    }

    @Override
    @Transactional
    public Venue rename(Actor actor, VenueId venueId, VenueName name) {
        RoomPolicy.requireAdministrator(actor);
        Venue venue = venues.findById(venueId).orElseThrow(VenueNotFound::new);
        VenueName previous = venue.name();
        venue.rename(actor, name);
        if (!previous.sameAs(name) && venues.existsActiveByKindAndName(venue.kind(), name)) {
            throw new VenueNameTaken();
        }
        Venue saved = venues.save(venue);
        log.atInfo().addKeyValue("venueId", saved.id().value()).log("Lugar renombrado");
        return saved;
    }
}
