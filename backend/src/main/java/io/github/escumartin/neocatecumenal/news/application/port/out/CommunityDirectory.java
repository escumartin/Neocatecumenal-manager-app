package io.github.escumartin.neocatecumenal.news.application.port.out;

import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.Map;
import java.util.Optional;

public interface CommunityDirectory {

    boolean lockForShare(CommunityId community);

    Optional<CommunityInfo> find(CommunityId community);

    Map<CommunityId, Integer> numbers();
}
