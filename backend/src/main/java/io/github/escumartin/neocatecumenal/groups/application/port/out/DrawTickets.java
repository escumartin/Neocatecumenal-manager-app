package io.github.escumartin.neocatecumenal.groups.application.port.out;

import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DrawTickets {

    String issue(UUID userId, PendingDraw draw);

    Optional<PendingDraw> redeem(UUID userId, String token, Instant now);

    void revoke(UUID drawId, Instant now);
}
