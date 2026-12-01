package io.github.escumartin.neocatecumenal.groups.application.port.out;

import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UsedDrawRepository {

    List<UsedDraw> findByCommunity(UUID communityId);

    Optional<UsedDraw> findById(UUID id);

    boolean insertIfAbsent(UsedDraw draw);

    void deleteAll(Set<UUID> ids);

    void removeMember(UUID memberId);

    int removeMembersNotIn(UUID communityId, Set<UUID> currentMembers);

    int deleteUndersized(UUID communityId);

    Set<UUID> communitiesWithHistory();

    void lockCommunity(UUID communityId);
}
