package io.github.escumartin.neocatecumenal.news.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import io.github.escumartin.neocatecumenal.identity.Role;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component("newsActorResolver")
public class ActorResolver {

    private final IdentityApi identity;

    public ActorResolver(IdentityApi identity) {
        this.identity = identity;
    }

    public Optional<Actor> currentActor() {
        return identity.currentUser()
                .map(user -> new Actor(roleOf(user.role()), new CommunityId(user.communityId())));
    }

    private static ActorRole roleOf(Role role) {
        return switch (role) {
            case REGISTERED -> ActorRole.REGISTERED;
            case MODERATOR -> ActorRole.MODERATOR;
            case ADMINISTRATOR -> ActorRole.ADMINISTRATOR;
        };
    }
}
