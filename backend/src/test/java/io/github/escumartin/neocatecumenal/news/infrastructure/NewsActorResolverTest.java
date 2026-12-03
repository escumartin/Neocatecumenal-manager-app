package io.github.escumartin.neocatecumenal.news.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.github.escumartin.neocatecumenal.identity.CurrentUser;
import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import io.github.escumartin.neocatecumenal.identity.Role;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.infrastructure.in.rest.ActorResolver;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(ActorResolver.class)
class NewsActorResolverTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID COMMUNITY = UUID.randomUUID();

    @MockitoBean
    private IdentityApi identity;

    @Autowired
    private ActorResolver resolver;

    private void signedInAs(Role role) {
        when(identity.currentUser()).thenReturn(Optional.of(new CurrentUser(USER, 123456, "Test Person", role,
                COMMUNITY)));
    }

    @Test
    void withoutASessionThereIsNoActor() {
        when(identity.currentUser()).thenReturn(Optional.empty());

        assertThat(resolver.currentActor()).isEmpty();
    }

    @Test
    void copiesOnlyTheRoleAndTheCommunity() {
        signedInAs(Role.MODERATOR);

        Optional<Actor> actor = resolver.currentActor();

        assertThat(actor).contains(new Actor(ActorRole.MODERATOR, new CommunityId(COMMUNITY)));
        assertThat(Arrays.stream(Actor.class.getRecordComponents()).map(component -> component.getName()))
                .containsExactly("role", "community");
    }

    @Test
    void mapsEveryIdentityRole() {
        signedInAs(Role.REGISTERED);
        assertThat(resolver.currentActor().orElseThrow().role()).isEqualTo(ActorRole.REGISTERED);

        signedInAs(Role.MODERATOR);
        assertThat(resolver.currentActor().orElseThrow().role()).isEqualTo(ActorRole.MODERATOR);

        signedInAs(Role.ADMINISTRATOR);
        assertThat(resolver.currentActor().orElseThrow().role()).isEqualTo(ActorRole.ADMINISTRATOR);
    }
}
