package io.github.escumartin.neocatecumenal.spaces.domain;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class Venue {

    private final VenueId id;
    private final VenueKind kind;
    private VenueName name;
    private boolean active;

    private Venue(VenueId id, VenueKind kind, VenueName name, boolean active) {
        this.id = Objects.requireNonNull(id);
        this.kind = Objects.requireNonNull(kind);
        this.name = Objects.requireNonNull(name);
        this.active = active;
    }

    public static Venue create(Actor actor, VenueKind kind, VenueName name) {
        RoomPolicy.requireAdministrator(actor);
        return new Venue(new VenueId(UUID.randomUUID()), kind, name, true);
    }

    public static Venue restore(VenueId id, VenueKind kind, VenueName name, boolean active) {
        return new Venue(id, kind, name, active);
    }

    public void rename(Actor actor, VenueName newName) {
        RoomPolicy.requireAdministrator(actor);
        requireActive();
        this.name = Objects.requireNonNull(newName);
    }

    public void deactivate(Actor actor, int activeFutureBookings) {
        RoomPolicy.requireAdministrator(actor);
        requireActive();
        if (activeFutureBookings > 0) {
            throw new VenueHasActiveBookings(activeFutureBookings);
        }
        this.active = false;
    }

    public void requireKindIn(Set<VenueKind> allowed) {
        if (!allowed.contains(kind)) {
            throw new VenueKindNotAllowed();
        }
    }

    public void requireActive() {
        if (!active) {
            throw new VenueInactive();
        }
    }

    public VenueId id() {
        return id;
    }

    public VenueKind kind() {
        return kind;
    }

    public VenueName name() {
        return name;
    }

    public boolean active() {
        return active;
    }
}
