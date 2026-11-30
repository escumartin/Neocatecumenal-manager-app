package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.service.GenerateRandomGroupsService;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GenerateRandomGroupsServiceTest {

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final GenerateRandomGroupsService service = new GenerateRandomGroupsService(rosters,
            RandomGeneratorFactory.of("L64X128MixRandom").create(11L));
    private final UUID own = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    private static List<GroupMember> members(int size) {
        return IntStream.range(0, size)
                .mapToObj(index -> new GroupMember("Given" + index, Optional.empty())).toList();
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void aRegisteredUserOrModeratorDrawsFromTheirOwnCommunity(RequesterRole role) {
        rosters.put(own, new Roster(true, members(7)));
        rosters.put(other, new Roster(true, members(3)));

        Draw draw = service.generate(new Requester(role, own), Optional.empty(), new GroupCount(3));

        assertThat(rosters.asked).containsExactly(own);
        assertThat(draw.groups().stream().mapToInt(group -> group.members().size()).sum()).isEqualTo(7);
    }

    @Test
    void anAdministratorDrawsFromTheCommunityTheyChoose() {
        rosters.put(other, new Roster(true, members(4)));

        Draw draw = service.generate(new Requester(RequesterRole.ADMINISTRATOR, own), Optional.of(other),
                new GroupCount(2));

        assertThat(rosters.asked).containsExactly(other);
        assertThat(draw.groups().stream().mapToInt(group -> group.members().size()).sum()).isEqualTo(4);
    }

    @Test
    void aCommunityWithoutMembersGivesEmptyGroups() {
        rosters.put(own, new Roster(true, List.of()));

        Draw draw = service.generate(new Requester(RequesterRole.REGISTERED, own), Optional.empty(),
                new GroupCount(4));

        assertThat(draw.groups()).hasSize(4).allSatisfy(group -> assertThat(group.members()).isEmpty());
    }

    @Test
    void anUnknownCommunityIsNotFound() {
        assertThatThrownBy(() -> service.generate(new Requester(RequesterRole.ADMINISTRATOR, own), Optional.of(other),
                new GroupCount(2)))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }

    @ParameterizedTest
    @EnumSource(RequesterRole.class)
    void aDeactivatedCommunityIsRejectedForEveryRole(RequesterRole role) {
        rosters.put(own, new Roster(false, members(5)));

        assertThatThrownBy(() -> service.generate(new Requester(role, own),
                role == RequesterRole.ADMINISTRATOR ? Optional.of(own) : Optional.empty(), new GroupCount(2)))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("COMMUNITY_DEACTIVATED"));
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"REGISTERED", "MODERATOR"})
    void anotherCommunityIsForbiddenAndTheRosterIsNeverRead(RequesterRole role) {
        rosters.put(other, new Roster(true, members(5)));

        assertThatThrownBy(() -> service.generate(new Requester(role, own), Optional.of(other), new GroupCount(2)))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("FORBIDDEN"));
        assertThat(rosters.asked).isEmpty();
    }

    @Test
    void anAdministratorWithoutACommunityIsAskedForOneAndTheRosterIsNeverRead() {
        assertThatThrownBy(() -> service.generate(new Requester(RequesterRole.ADMINISTRATOR, own), Optional.empty(),
                new GroupCount(2)))
                .isInstanceOfSatisfying(GroupsFieldInvalid.class,
                        e -> assertThat(e.field()).isEqualTo("communityId"));
        assertThat(rosters.asked).isEmpty();
    }
}
