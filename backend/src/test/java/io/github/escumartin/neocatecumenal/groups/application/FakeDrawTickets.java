package io.github.escumartin.neocatecumenal.groups.application;

import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class FakeDrawTickets implements DrawTickets {

    final Map<String, PendingDraw> issued = new HashMap<>();
    final Map<String, UUID> owners = new HashMap<>();
    final List<UUID> revoked = new ArrayList<>();
    final List<Instant> revokedAt = new ArrayList<>();

    @Override
    public String issue(UUID userId, PendingDraw draw) {
        String token = "token-" + issued.size();
        issued.put(token, draw);
        owners.put(token, userId);
        return token;
    }

    @Override
    public Optional<PendingDraw> redeem(UUID userId, String token, Instant now) {
        return Optional.ofNullable(issued.get(token))
                .filter(draw -> userId.equals(owners.get(token)))
                .filter(draw -> !revoked.contains(draw.drawId()));
    }

    @Override
    public void revoke(UUID drawId, Instant now) {
        revoked.add(drawId);
        revokedAt.add(now);
    }

    void expire(String token) {
        issued.remove(token);
    }
}
