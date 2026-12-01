package io.github.escumartin.neocatecumenal.community;

import java.util.Optional;
import java.util.UUID;

public record RosterMember(UUID id, String givenName, Optional<String> surnames, Optional<UUID> spouseId) {
}
