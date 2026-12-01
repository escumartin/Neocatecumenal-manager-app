package io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.identity.CurrentUser;
import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import io.github.escumartin.neocatecumenal.identity.Role;
import org.springframework.stereotype.Component;

@Component("groupsRequesterResolver")
public class RequesterResolver {

    private final IdentityApi identity;

    public RequesterResolver(IdentityApi identity) {
        this.identity = identity;
    }

    public Requester currentRequester() {
        CurrentUser user = identity.currentUser().orElseThrow(() -> new GroupsDomainException("UNAUTHENTICATED"));
        return new Requester(user.userId(), requesterRole(user.role()), user.communityId());
    }

    private static RequesterRole requesterRole(Role role) {
        return switch (role) {
            case REGISTERED -> RequesterRole.REGISTERED;
            case MODERATOR -> RequesterRole.MODERATOR;
            case ADMINISTRATOR -> RequesterRole.ADMINISTRATOR;
        };
    }
}
