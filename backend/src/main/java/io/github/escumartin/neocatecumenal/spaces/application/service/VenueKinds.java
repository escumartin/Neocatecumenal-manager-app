package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import java.util.Set;
import java.util.stream.Collectors;

final class VenueKinds {

    private VenueKinds() {
    }

    static Set<VenueKind> of(Set<PlaceKind> placeKinds) {
        return placeKinds.stream().filter(kind -> kind != PlaceKind.ROOM)
                .map(kind -> VenueKind.valueOf(kind.name())).collect(Collectors.toSet());
    }
}
