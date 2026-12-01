package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.UUID;

public final class Requesters {

    public static final UUID USER = UUID.fromString("00000000-0000-0000-0000-00000000a001");

    private Requesters() {
    }

    public static Requester of(RequesterRole role, UUID communityId) {
        return new Requester(USER, role, communityId);
    }
}
