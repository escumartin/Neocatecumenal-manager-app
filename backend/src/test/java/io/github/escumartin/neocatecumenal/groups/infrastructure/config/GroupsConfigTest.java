package io.github.escumartin.neocatecumenal.groups.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class GroupsConfigTest {

    private final Supplier<RandomGenerator> generators = new GroupsConfig().groupsRandomGenerators();

    @Test
    void everySearchGetsANewGenerator() {
        RandomGenerator first = generators.get();
        RandomGenerator second = generators.get();

        assertThat(first).isNotSameAs(second);
    }

    @Test
    void theGeneratorsAreL64X128MixRandom() {
        assertThat(generators.get().getClass().getSimpleName()).isEqualTo("L64X128MixRandom");
    }

    @Test
    void theGeneratorsAreSeededIndependentlyOfEachOther() {
        Set<Long> firstOutputs = new HashSet<>();
        for (int index = 0; index < 50; index++) {
            firstOutputs.add(generators.get().nextLong());
        }

        assertThat(firstOutputs).hasSize(50);
    }
}
