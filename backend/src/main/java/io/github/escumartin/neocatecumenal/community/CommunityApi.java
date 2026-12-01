package io.github.escumartin.neocatecumenal.community;

import java.util.Optional;
import java.util.UUID;

public interface CommunityApi {

    Optional<CommunityRoster> roster(UUID communityId);

    Optional<UUID> communityOfMember(UUID memberId);
}
