package io.github.escumartin.neocatecumenal.news.infrastructure.out.identity;

import io.github.escumartin.neocatecumenal.identity.CommunityRef;
import io.github.escumartin.neocatecumenal.identity.IdentityApi;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component("newsCommunityDirectory")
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

    @Override
    public Map<CommunityId, Integer> numbers() {
        return identity.communities().stream()
                .collect(Collectors.toMap(community -> new CommunityId(community.id()), CommunityRef::number));
    }
}
