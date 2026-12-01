package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest.RequesterResolver;
import io.github.escumartin.neocatecumenal.identity.CurrentUser;
import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import io.github.escumartin.neocatecumenal.identity.Role;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RequesterResolverTest {

    private final IdentityApi identity = mock(IdentityApi.class);
    private final RequesterResolver resolver = new RequesterResolver(identity);

    @ParameterizedTest
    @EnumSource(Role.class)
    void copiesOnlyTheUserTheRoleAndTheCommunity(Role role) {
        UUID userId = UUID.randomUUID();
        UUID communityId = UUID.randomUUID();
        when(identity.currentUser()).thenReturn(Optional.of(
                new CurrentUser(userId, 654321, "Test Person", role, communityId)));

        Requester requester = resolver.currentRequester();

        assertThat(requester).isEqualTo(new Requester(userId, RequesterRole.valueOf(role.name()), communityId));
    }

    @Test
    void withoutACurrentUserTheCallIsUnauthenticated() {
        when(identity.currentUser()).thenReturn(Optional.empty());

        assertThatThrownBy(resolver::currentRequester).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("UNAUTHENTICATED"));
    }
}
