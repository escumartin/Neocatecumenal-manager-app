package io.github.escumartin.neocatecumenal.agenda.infrastructure.out.identity;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component("agendaCommunityDirectory")
public class IdentityCommunityDirectoryAdapter implements CommunityDirectory {

    private final IdentityApi identity;

    IdentityCommunityDirectoryAdapter(IdentityApi identity) {
        this.identity = identity;
    }

    @Override
    public boolean lockForShare(CommunityId id) {
        return identity.lockCommunityForShare(id.value());
    }

    @Override
    public Optional<CommunityInfo> find(CommunityId id) {
        return identity.community(id.value()).map(community -> new CommunityInfo(community.number(),
                community.active()));
    }
}
