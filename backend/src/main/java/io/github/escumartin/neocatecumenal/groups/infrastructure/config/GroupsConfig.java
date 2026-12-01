package io.github.escumartin.neocatecumenal.groups.infrastructure.config;

import io.github.escumartin.neocatecumenal.groups.application.port.in.DeleteUsedDraw;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ForgetMember;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ListMemberUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ListUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.MarkDrawUsed;
import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.application.service.DeleteUsedDrawService;
import io.github.escumartin.neocatecumenal.groups.application.service.ForgetMemberService;
import io.github.escumartin.neocatecumenal.groups.application.service.GenerateRandomGroupsService;
import io.github.escumartin.neocatecumenal.groups.application.service.ListMemberUsedDrawsService;
import io.github.escumartin.neocatecumenal.groups.application.service.ListUsedDrawsService;
import io.github.escumartin.neocatecumenal.groups.application.service.MarkDrawUsedService;
import io.github.escumartin.neocatecumenal.groups.application.service.PurgeUsedDrawsService;
import io.github.escumartin.neocatecumenal.groups.domain.SearchBudget;
import io.github.escumartin.neocatecumenal.groups.infrastructure.out.metrics.MicrometerGroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.infrastructure.out.tickets.AesGcmDrawTickets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionOperations;

@Configuration
class GroupsConfig {

    private static final int SEED_BYTES = 32;

    @Bean("groupsRandomGenerators")
    Supplier<RandomGenerator> groupsRandomGenerators() {
        SecureRandom seeds = new SecureRandom();
        RandomGeneratorFactory<RandomGenerator> factory = RandomGeneratorFactory.of("L64X128MixRandom");
        return () -> {
            byte[] seed = new byte[SEED_BYTES];
            seeds.nextBytes(seed);
            return factory.create(seed);
        };
    }

    @Bean
    GroupsMetrics groupsMetrics(MeterRegistry registry) {
        return new MicrometerGroupsMetrics(registry);
    }

    @Bean
    SearchBudget groupsSearchBudget(@Value("${neocat.groups.search.limit}") Duration limit,
            @Value("${neocat.groups.search.max-iterations}") long maxIterations) {
        return new SearchBudget(limit, maxIterations, System::nanoTime);
    }

    @Bean
    DrawTickets drawTickets() {
        return new AesGcmDrawTickets();
    }

    @Bean
    GenerateRandomGroups generateRandomGroups(CommunityRosters rosters, UsedDrawRepository usedDraws,
            DrawTickets tickets, @Qualifier("groupsRandomGenerators") Supplier<RandomGenerator> randoms,
            SearchBudget budget, Clock clock, GroupsMetrics metrics) {
        return new GenerateRandomGroupsService(rosters, usedDraws, tickets, randoms, budget, clock, metrics);
    }

    @Bean
    MarkDrawUsed markDrawUsed(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics) {
        return new MarkDrawUsedService(rosters, usedDraws, tickets, clock, metrics);
    }

    @Bean
    ListUsedDraws listUsedDraws(CommunityRosters rosters, UsedDrawRepository usedDraws) {
        return new ListUsedDrawsService(rosters, usedDraws);
    }

    @Bean
    DeleteUsedDraw deleteUsedDraw(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics) {
        return new DeleteUsedDrawService(rosters, usedDraws, tickets, clock, metrics);
    }

    @Bean
    ListMemberUsedDraws listMemberUsedDraws(CommunityRosters rosters, UsedDrawRepository usedDraws) {
        return new ListMemberUsedDrawsService(rosters, usedDraws);
    }

    @Bean
    ForgetMember forgetMember(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics) {
        return new ForgetMemberService(rosters, usedDraws, tickets, clock, metrics);
    }

    @Bean
    PurgeUsedDraws purgeUsedDraws(CommunityRosters rosters, UsedDrawRepository usedDraws, DrawTickets tickets,
            Clock clock, GroupsMetrics metrics, TransactionOperations transactions) {
        return new PurgeUsedDrawsService(rosters, usedDraws, tickets, clock, metrics, transactions);
    }
}
