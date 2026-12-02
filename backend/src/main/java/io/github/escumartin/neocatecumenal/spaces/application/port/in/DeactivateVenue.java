package io.github.escumartin.neocatecumenal.spaces.application.port.in;

import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;

public interface DeactivateVenue {

    void deactivate(Actor actor, VenueId venueId);
}
