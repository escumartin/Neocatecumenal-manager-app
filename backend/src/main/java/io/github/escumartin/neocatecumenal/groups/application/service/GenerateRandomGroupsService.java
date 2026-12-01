package io.github.escumartin.neocatecumenal.groups.application.service;

import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GeneratedDraw;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.CompanionHistory;
import io.github.escumartin.neocatecumenal.groups.domain.CompanionSearch;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.GroupingPolicy;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.domain.SearchBudget;
import io.github.escumartin.neocatecumenal.groups.domain.SearchOutcome;
import io.github.escumartin.neocatecumenal.groups.domain.SplitMode;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

public class GenerateRandomGroupsService implements GenerateRandomGroups {

    private final CommunityRosters rosters;
    private final UsedDrawRepository usedDraws;
    private final DrawTickets tickets;
    private final Supplier<RandomGenerator> randoms;
    private final SearchBudget budget;
    private final Clock clock;
    private final GroupsMetrics metrics;

    public GenerateRandomGroupsService(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Supplier<RandomGenerator> randoms, SearchBudget budget, Clock clock, GroupsMetrics metrics) {
        this.rosters = rosters;
        this.usedDraws = usedDraws;
        this.tickets = tickets;
        this.randoms = randoms;
        this.budget = budget;
        this.clock = clock;
        this.metrics = metrics;
    }

    @Override
    public GeneratedDraw generate(Requester requester, Optional<UUID> communityId, GroupCount count,
            SplitMode mode) {
        UUID target = GroupingPolicy.resolveCommunity(requester, communityId);
        CommunityRosters.Roster roster = rosters.rosterOf(target)
                .orElseThrow(() -> new GroupsDomainException("NOT_FOUND"));
        if (!roster.active()) {
            throw new GroupsDomainException("COMMUNITY_DEACTIVATED");
        }
        CompanionHistory history = CompanionHistory.replay(usedDraws.findByCommunity(target), roster.members());
        long started = budget.nanoTime().getAsLong();
        SearchOutcome outcome = CompanionSearch.search(roster.members(), count, mode, history, budget,
                randoms.get());
        metrics.drawSearched(resultOf(outcome, history),
                Duration.ofNanos(budget.nanoTime().getAsLong() - started));
        Draw draw = outcome.best();
        return new GeneratedDraw(draw, tokenFor(requester, target, count, draw));
    }

    private static GroupsMetrics.SearchResult resultOf(SearchOutcome outcome, CompanionHistory history) {
        if (!history.hasWeights()) {
            return GroupsMetrics.SearchResult.NO_HISTORY;
        }
        if (outcome.avoidedEveryRepeat()) {
            return GroupsMetrics.SearchResult.NO_REPEATS;
        }
        return outcome.improved() ? GroupsMetrics.SearchResult.IMPROVED : GroupsMetrics.SearchResult.UNCHANGED;
    }

    private Optional<String> tokenFor(Requester requester, UUID communityId, GroupCount count, Draw draw) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        draw.groups().forEach(group -> group.members().forEach(member -> groupOf.put(member.id(), group.number())));
        if (requester.role() == RequesterRole.REGISTERED || groupOf.size() < 2) {
            return Optional.empty();
        }
        return Optional.of(tickets.issue(requester.userId(),
                new PendingDraw(UUID.randomUUID(), communityId, clock.instant(), count.value(), groupOf)));
    }
}
