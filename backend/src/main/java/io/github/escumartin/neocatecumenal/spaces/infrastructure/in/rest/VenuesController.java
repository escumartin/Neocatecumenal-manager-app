package io.github.escumartin.neocatecumenal.spaces.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.api.VenuesApi;
import io.github.escumartin.neocatecumenal.generated.model.Venue;
import io.github.escumartin.neocatecumenal.generated.model.VenueInput;
import io.github.escumartin.neocatecumenal.generated.model.VenueRename;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.CreateVenue;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.DeactivateVenue;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.ListVenues;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.RenameVenue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class VenuesController implements VenuesApi {

    private final ActorResolver actors;
    private final ListVenues listVenues;
    private final CreateVenue createVenue;
    private final RenameVenue renameVenue;
    private final DeactivateVenue deactivateVenue;

    VenuesController(ActorResolver actors, ListVenues listVenues, CreateVenue createVenue, RenameVenue renameVenue,
            DeactivateVenue deactivateVenue) {
        this.actors = actors;
        this.listVenues = listVenues;
        this.createVenue = createVenue;
        this.renameVenue = renameVenue;
        this.deactivateVenue = deactivateVenue;
    }

    @Override
    public ResponseEntity<List<Venue>> listVenues() {
        actors.currentActor();
        return ResponseEntity.ok(listVenues.list().stream().map(VenuesMapper::toResponse).toList());
    }

    @Override
    public ResponseEntity<Venue> createVenue(VenueInput venueInput) {
        var created = createVenue.create(actors.currentActor(), VenuesMapper.toKind(venueInput.getKind()),
                VenuesMapper.toName(venueInput.getName()));
        return ResponseEntity.created(URI.create("/api/venues/" + created.id().value()))
                .body(VenuesMapper.toResponse(created));
    }

    @Override
    public ResponseEntity<Venue> renameVenue(UUID venueId, VenueRename venueRename) {
        var renamed = renameVenue.rename(actors.currentActor(), new VenueId(venueId),
                VenuesMapper.toName(venueRename.getName()));
        return ResponseEntity.ok(VenuesMapper.toResponse(renamed));
    }

    @Override
    public ResponseEntity<Void> deactivateVenue(UUID venueId) {
        deactivateVenue.deactivate(actors.currentActor(), new VenueId(venueId));
        return ResponseEntity.noContent().build();
    }
}
