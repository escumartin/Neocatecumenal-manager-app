package io.github.escumartin.neocatecumenal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void modulesAreValid() {
        ApplicationModules.of(NeocatecumenalApplication.class).verify();
    }

    @Test
    void newsDependsOnlyOnIdentityAndCommunity() {
        ApplicationModules modules = ApplicationModules.of(NeocatecumenalApplication.class);
        ApplicationModule news = modules.getModuleByName("news").orElseThrow();

        assertThat(news.getDirectDependencies(modules).uniqueModules().map(ApplicationModule::getIdentifier)
                .map(Object::toString).collect(Collectors.toSet()))
                .isSubsetOf("identity", "community", "generated");
    }

    @Test
    void communityDoesNotDependOnNews() {
        ApplicationModules modules = ApplicationModules.of(NeocatecumenalApplication.class);
        ApplicationModule community = modules.getModuleByName("community").orElseThrow();

        assertThat(community.getDirectDependencies(modules).uniqueModules().map(ApplicationModule::getIdentifier)
                .map(Object::toString).collect(Collectors.toSet()))
                .doesNotContain("news");
    }
}
