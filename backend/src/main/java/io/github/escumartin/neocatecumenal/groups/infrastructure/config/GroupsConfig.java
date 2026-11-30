package io.github.escumartin.neocatecumenal.groups.infrastructure.config;

import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters;
import io.github.escumartin.neocatecumenal.groups.application.service.GenerateRandomGroupsService;
import java.security.SecureRandom;
import java.util.random.RandomGenerator;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class GroupsConfig {

    @Bean("groupsRandomGenerator")
    RandomGenerator groupsRandomGenerator() {
        return new SecureRandom();
    }

    @Bean
    GenerateRandomGroups generateRandomGroups(CommunityRosters rosters,
            @Qualifier("groupsRandomGenerator") RandomGenerator random) {
        return new GenerateRandomGroupsService(rosters, random);
    }
}
