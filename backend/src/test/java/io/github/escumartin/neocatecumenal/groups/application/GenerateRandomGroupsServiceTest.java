package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GeneratedDraw;
import io.github.escumartin.neocatecumenal.groups.application.service.GenerateRandomGroupsService;
import io.github.escumartin.neocatecumenal.groups.domain.CompanionHistory;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.DrawCost;
import io.github.escumartin.neocatecumenal.groups.domain.Group;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import io.github.escumartin.neocatecumenal.groups.domain.Requesters;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.domain.SearchBudget;
import io.github.escumartin.neocatecumenal.groups.domain.SplitMode;
import io.github.escumartin.neocatecumenal.groups.domain.UnitDeal;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraws;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GenerateRandomGroupsServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    private static final long SEED = 11L;

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final FakeUsedDraws usedDraws = new FakeUsedDraws();
    private final FakeDrawTickets tickets = new FakeDrawTickets();
    private final RecordingGroupsMetrics metrics = new RecordingGroupsMetrics();
    private final RandomGenerator shared = seeded(SEED);
    private final GenerateRandomGroupsService service = new GenerateRandomGroupsService(rosters, usedDraws, tickets,
            () -> shared, SearchBudget.iterations(20_000), Clock.fixed(NOW, ZoneOffset.UTC), metrics);
    private final UUID own = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    private static RandomGenerator seeded(long seed) {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
    }

    private static List<GroupMember> members(int size) {
        return IntStream.range(0, size)
                .mapToObj(index -> GroupMembers.member("Given" + index)).toList();
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void aRegisteredUserOrModeratorDrawsFromTheirOwnCommunity(RequesterRole role) {
        rosters.put(own, new Roster(true, members(7)));
        rosters.put(other, new Roster(true, members(3)));

        Draw draw = service.generate(Requesters.of(role, own), Optional.empty(), new GroupCount(3),
                SplitMode.KEEP_COUPLES).draw();

        assertThat(rosters.asked).containsExactly(own);
        assertThat(draw.groups().stream().mapToInt(group -> group.members().size()).sum()).isEqualTo(7);
    }

    @Test
    void anAdministratorDrawsFromTheCommunityTheyChoose() {
        rosters.put(other, new Roster(true, members(4)));

        Draw draw = service.generate(Requesters.of(RequesterRole.ADMINISTRATOR, own), Optional.of(other),
                new GroupCount(2), SplitMode.KEEP_COUPLES).draw();

        assertThat(rosters.asked).containsExactly(other);
        assertThat(draw.groups().stream().mapToInt(group -> group.members().size()).sum()).isEqualTo(4);
    }

    @Test
    void aCommunityWithoutMembersGivesEmptyGroups() {
        rosters.put(own, new Roster(true, List.of()));

        Draw draw = service.generate(Requesters.of(RequesterRole.REGISTERED, own), Optional.empty(),
                new GroupCount(4), SplitMode.KEEP_COUPLES).draw();

        assertThat(draw.groups()).hasSize(4).allSatisfy(group -> assertThat(group.members()).isEmpty());
    }

    @Test
    void anUnknownCommunityIsNotFound() {
        assertThatThrownBy(() -> service.generate(Requesters.of(RequesterRole.ADMINISTRATOR, own), Optional.of(other),
                new GroupCount(2), SplitMode.KEEP_COUPLES))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }

    @ParameterizedTest
    @EnumSource(RequesterRole.class)
    void aDeactivatedCommunityIsRejectedForEveryRole(RequesterRole role) {
        rosters.put(own, new Roster(false, members(5)));

        assertThatThrownBy(() -> service.generate(Requesters.of(role, own),
                role == RequesterRole.ADMINISTRATOR ? Optional.of(own) : Optional.empty(), new GroupCount(2),
                SplitMode.KEEP_COUPLES))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("COMMUNITY_DEACTIVATED"));
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void anotherCommunityIsForbiddenAndTheRosterIsNeverRead(RequesterRole role) {
        rosters.put(other, new Roster(true, members(5)));

        assertThatThrownBy(() -> service.generate(Requesters.of(role, own), Optional.of(other), new GroupCount(2),
                SplitMode.KEEP_COUPLES))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("FORBIDDEN"));
        assertThat(rosters.asked).isEmpty();
    }

    @Test
    void anAdministratorWithoutACommunityIsAskedForOneAndTheRosterIsNeverRead() {
        assertThatThrownBy(() -> service.generate(Requesters.of(RequesterRole.ADMINISTRATOR, own), Optional.empty(),
                new GroupCount(2), SplitMode.KEEP_COUPLES))
                .isInstanceOfSatisfying(GroupsFieldInvalid.class,
                        e -> assertThat(e.field()).isEqualTo("communityId"));
        assertThat(rosters.asked).isEmpty();
    }

    @Test
    void theDrawKeepsTheMarriagesOfTheRosterTogetherAndRecordsTheMode() {
        List<GroupMember> roster = new ArrayList<>(GroupMembers.couple("Ana", "Luis"));
        roster.addAll(GroupMembers.couple("Eva", "Pepe"));
        roster.addAll(members(4));
        rosters.put(own, new Roster(true, roster));

        GeneratedDraw generated = service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(),
                new GroupCount(3), SplitMode.KEEP_COUPLES);

        assertThat(generated.draw().mode()).isEqualTo(SplitMode.KEEP_COUPLES);
        generated.draw().groups().forEach(group -> {
            assertThat(group.members().contains(roster.get(0))).isEqualTo(group.members().contains(roster.get(1)));
            assertThat(group.members().contains(roster.get(2))).isEqualTo(group.members().contains(roster.get(3)));
        });
    }

    @Test
    void thePolicyDecidesTheCommunityToDrawFrom() {
        rosters.put(other, new Roster(true, members(4)));

        service.generate(Requesters.of(RequesterRole.ADMINISTRATOR, own), Optional.of(other), new GroupCount(2),
                SplitMode.KEEP_COUPLES);

        assertThat(rosters.asked).containsExactly(other);
        assertThat(usedDraws.calls).containsExactly("findByCommunity");
    }

    private static UsedDraw used(UUID community, int order, Draw draw) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        draw.groups().forEach(group -> group.members().forEach(member -> groupOf.put(member.id(), group.number())));
        return UsedDraws.of(UUID.randomUUID(), community, UsedDraws.START.plusSeconds(order), groupOf,
                draw.groups().size());
    }

    private static Draw splitInPairs(List<GroupMember> roster) {
        return new Draw(List.of(new Group(1, roster.subList(0, 2)), new Group(2, roster.subList(2, 4)),
                new Group(3, roster.subList(4, 6))));
    }

    @Test
    void theDrawAvoidsTheCompanionsOfTheUsedDrawsOfTheCommunity() {
        List<GroupMember> roster = members(6);
        rosters.put(own, new Roster(true, roster));
        usedDraws.add(used(own, 1, splitInPairs(roster)));
        CompanionHistory history = CompanionHistory.replay(usedDraws.all(), roster);

        for (int attempt = 0; attempt < 30; attempt++) {
            Draw draw = service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(),
                    new GroupCount(3), SplitMode.KEEP_COUPLES).draw();

            assertThat(history.costOf(draw)).isEqualTo(new DrawCost(0, 0));
        }
    }

    @Test
    void theUsedDrawsOfAnotherCommunityDoNotInfluenceTheDraw() {
        List<GroupMember> roster = members(6);
        rosters.put(own, new Roster(true, roster));
        usedDraws.add(used(other, 1, splitInPairs(roster)));

        service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(), new GroupCount(2),
                SplitMode.KEEP_COUPLES);

        assertThat(usedDraws.calls).containsExactly("findByCommunity");
        assertThat(CompanionHistory.replay(usedDraws.findByCommunity(own), roster).hasWeights()).isFalse();
    }

    @Test
    void theReturnedDrawNeverCostsMoreThanTheConstructionOfThatGeneration() {
        List<GroupMember> roster = new ArrayList<>(GroupMembers.couple("Ana", "Luis"));
        roster.addAll(GroupMembers.couple("Eva", "Pepe"));
        roster.addAll(members(10));
        rosters.put(own, new Roster(true, roster));
        for (int order = 1; order <= 5; order++) {
            usedDraws.add(used(own, order, UnitDeal.deal(roster, new GroupCount(3), SplitMode.KEEP_COUPLES,
                    seeded(100 + order))));
        }
        CompanionHistory history = CompanionHistory.replay(usedDraws.all(), roster);

        Draw generated = service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(),
                new GroupCount(3), SplitMode.KEEP_COUPLES).draw();

        Draw construction = UnitDeal.deal(roster, new GroupCount(3), SplitMode.KEEP_COUPLES, seeded(SEED));
        assertThat(history.costOf(generated)).isLessThanOrEqualTo(history.costOf(construction));
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"MODERATOR", "ADMINISTRATOR"})
    void aManagerOfTheCommunityReceivesATokenForTheDrawShown(RequesterRole role) {
        rosters.put(own, new Roster(true, members(6)));

        GeneratedDraw generated = service.generate(Requesters.of(role, own), Optional.of(own), new GroupCount(3),
                SplitMode.KEEP_COUPLES);

        PendingDraw pending = tickets.redeem(Requesters.USER, generated.drawToken().orElseThrow(), NOW).orElseThrow();
        assertThat(pending.communityId()).isEqualTo(own);
        assertThat(pending.groupCount()).isEqualTo(3);
        assertThat(pending.issuedAt()).isEqualTo(NOW);
        Map<MemberRef, Integer> shown = new HashMap<>();
        generated.draw().groups().forEach(group -> group.members().forEach(member ->
                shown.put(member.id(), group.number())));
        assertThat(pending.groupOf()).isEqualTo(shown);
    }

    @Test
    void aRegisteredUserNeverReceivesAToken() {
        rosters.put(own, new Roster(true, members(6)));

        GeneratedDraw generated = service.generate(Requesters.of(RequesterRole.REGISTERED, own), Optional.empty(),
                new GroupCount(3), SplitMode.KEEP_COUPLES);

        assertThat(generated.drawToken()).isEmpty();
        assertThat(tickets.issued).isEmpty();
    }

    @Test
    void aDrawWithNothingToMarkHasNoToken() {
        rosters.put(own, new Roster(true, members(1)));

        GeneratedDraw generated = service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(),
                new GroupCount(3), SplitMode.KEEP_COUPLES);

        assertThat(generated.drawToken()).isEmpty();
    }

    @Test
    void everyGenerationGetsItsOwnDrawIdentifier() {
        rosters.put(own, new Roster(true, members(6)));
        Requester moderator = Requesters.of(RequesterRole.MODERATOR, own);

        service.generate(moderator, Optional.empty(), new GroupCount(3), SplitMode.KEEP_COUPLES);
        service.generate(moderator, Optional.empty(), new GroupCount(3), SplitMode.KEEP_COUPLES);

        assertThat(tickets.issued.values().stream().map(PendingDraw::drawId).distinct()).hasSize(2);
    }

    @Test
    void generatingStoresNothingAndAnUnmarkedDrawDoesNotInfluenceTheNextOne() {
        List<GroupMember> roster = members(6);
        rosters.put(own, new Roster(true, roster));
        Requester moderator = Requesters.of(RequesterRole.MODERATOR, own);

        service.generate(moderator, Optional.empty(), new GroupCount(3), SplitMode.KEEP_COUPLES);
        service.generate(moderator, Optional.empty(), new GroupCount(3), SplitMode.KEEP_COUPLES);

        assertThat(usedDraws.stored).isEmpty();
        assertThat(usedDraws.calls).containsOnly("findByCommunity");
    }

    @Test
    void theTokenIsIssuedForTheRequestingUser() {
        rosters.put(own, new Roster(true, members(6)));
        UUID user = UUID.randomUUID();

        GeneratedDraw generated = service.generate(new Requester(user, RequesterRole.MODERATOR, own),
                Optional.empty(), new GroupCount(3), SplitMode.KEEP_COUPLES);

        assertThat(tickets.owners.get(generated.drawToken().orElseThrow())).isEqualTo(user);
    }

    @Test
    void everySearchGetsItsOwnRandomGenerator() {
        rosters.put(own, new Roster(true, members(6)));
        List<RandomGenerator> supplied = new ArrayList<>();
        GenerateRandomGroupsService perSearch = new GenerateRandomGroupsService(rosters, usedDraws, tickets, () -> {
            RandomGenerator generator = seeded(supplied.size());
            supplied.add(generator);
            return generator;
        }, SearchBudget.iterations(100), Clock.fixed(NOW, ZoneOffset.UTC), metrics);

        perSearch.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(), new GroupCount(3),
                SplitMode.KEEP_COUPLES);
        perSearch.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(), new GroupCount(3),
                SplitMode.KEEP_COUPLES);

        assertThat(supplied).hasSize(2);
        assertThat(supplied.get(0)).isNotSameAs(supplied.get(1));
    }

    @Test
    void aSearchWithoutHistoryIsCountedAsSuchAndTimed() {
        rosters.put(own, new Roster(true, members(6)));

        service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(), new GroupCount(3),
                SplitMode.KEEP_COUPLES);

        assertThat(metrics.searched).containsExactly(GroupsMetrics.SearchResult.NO_HISTORY);
        assertThat(metrics.searchTimes).hasSize(1);
        assertThat(metrics.searchTimes.getFirst().isNegative()).isFalse();
    }

    @Test
    void aSearchThatAvoidsEveryRepeatIsCountedAsNoRepeats() {
        List<GroupMember> roster = members(6);
        rosters.put(own, new Roster(true, roster));
        usedDraws.add(used(own, 1, splitInPairs(roster)));

        service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(), new GroupCount(3),
                SplitMode.KEEP_COUPLES);

        assertThat(metrics.searched).containsExactly(GroupsMetrics.SearchResult.NO_REPEATS);
    }

    @Test
    void aRejectedRequestIsNotCountedAsASearch() {
        assertThatThrownBy(() -> service.generate(Requesters.of(RequesterRole.MODERATOR, own), Optional.empty(),
                new GroupCount(3), SplitMode.KEEP_COUPLES)).isInstanceOf(GroupsDomainException.class);

        assertThat(metrics.searched).isEmpty();
    }
}
