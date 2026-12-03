package io.github.escumartin.neocatecumenal.news.application;

import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class FakeCommunityDirectory implements CommunityDirectory {

    private final Map<CommunityId, CommunityInfo> communities = new HashMap<>();
    private final List<String> trace;
    private int numbersCalls;

    FakeCommunityDirectory() {
        this(new ArrayList<>());
    }

    FakeCommunityDirectory(List<String> trace) {
        this.trace = trace;
    }

    void add(CommunityId id, int number) {
        communities.put(id, new CommunityInfo(number, true));
    }

    void addDeactivated(CommunityId id, int number) {
        communities.put(id, new CommunityInfo(number, false));
    }

    int numbersCalls() {
        return numbersCalls;
    }

    @Override
    public boolean lockForShare(CommunityId community) {
        trace.add("lock:" + community.value());
        return communities.containsKey(community);
    }

    @Override
    public Optional<CommunityInfo> find(CommunityId community) {
        return Optional.ofNullable(communities.get(community));
    }

    @Override
    public Map<CommunityId, Integer> numbers() {
        numbersCalls++;
        Map<CommunityId, Integer> numbers = new HashMap<>();
        communities.forEach((id, info) -> numbers.put(id, info.number()));
        return numbers;
    }
}
