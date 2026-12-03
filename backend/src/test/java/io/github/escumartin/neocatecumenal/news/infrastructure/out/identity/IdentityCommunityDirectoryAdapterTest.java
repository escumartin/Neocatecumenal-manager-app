package io.github.escumartin.neocatecumenal.news.infrastructure.out.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.escumartin.neocatecumenal.identity.CommunityRef;
import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityCommunityDirectoryAdapterTest {

    private final IdentityApi identity = mock(IdentityApi.class);
    private final IdentityCommunityDirectoryAdapter directory = new IdentityCommunityDirectoryAdapter(identity);

    @Test
    void lockForShareDelegatesToIdentity() {
        UUID id = UUID.randomUUID();
        when(identity.lockCommunityForShare(id)).thenReturn(true);

        assertThat(directory.lockForShare(new CommunityId(id))).isTrue();
    }

    @Test
    void lockForShareReportsAMissingCommunity() {
        UUID id = UUID.randomUUID();
        when(identity.lockCommunityForShare(id)).thenReturn(false);

        assertThat(directory.lockForShare(new CommunityId(id))).isFalse();
    }

    @Test
    void findMapsNumberAndActiveFlag() {
        UUID id = UUID.randomUUID();
        when(identity.community(id)).thenReturn(Optional.of(new CommunityRef(id, 7, false)));

        assertThat(directory.find(new CommunityId(id))).contains(new CommunityInfo(7, false));
    }

    @Test
    void findOfAnUnknownCommunityIsEmpty() {
        UUID id = UUID.randomUUID();
        when(identity.community(id)).thenReturn(Optional.empty());

        assertThat(directory.find(new CommunityId(id))).isEmpty();
    }

    @Test
    void numbersMapsEveryCommunityIdToItsNumber() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(identity.communities()).thenReturn(List.of(new CommunityRef(first, 1, true),
                new CommunityRef(second, 2, false)));

        assertThat(directory.numbers()).isEqualTo(Map.of(new CommunityId(first), 1, new CommunityId(second), 2));
    }
}
