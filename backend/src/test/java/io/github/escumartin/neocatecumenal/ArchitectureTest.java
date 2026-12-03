package io.github.escumartin.neocatecumenal;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("io.github.escumartin.neocatecumenal");

    @Test
    void domainDoesNotDependOnSpringOrPersistence() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void domainDoesNotDependOnJackson() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("com.fasterxml..", "tools.jackson..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void applicationDoesNotDependOnInfrastructure() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void groupsPersistsOnlyThroughItsPersistenceAdapter() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.groups..")
                .and().resideOutsideOfPackage("io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence..")
                .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "org.springframework.data..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void groupsDomainDoesNotDependOnFrameworksOrCryptography() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.groups.domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                        "com.fasterxml..", "tools.jackson..", "javax.crypto..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void groupsApplicationDoesNotDependOnFrameworksOtherThanTransactionDemarcation() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.groups.application..")
                .should().dependOnClassesThat(JavaClass.Predicates.resideInAnyPackage("org.springframework..")
                        .and(DescribedPredicate.not(JavaClass.Predicates.resideInAPackage(
                                "org.springframework.transaction.."))))
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void groupsApplicationDoesNotDependOnPersistenceJacksonOrCryptography() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.groups.application..")
                .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "com.fasterxml..",
                        "tools.jackson..", "javax.crypto..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void communityDoesNotImportGroups() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.community..")
                .should().dependOnClassesThat().resideInAPackage("io.github.escumartin.neocatecumenal.groups..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void communityEventsCarryOnlyIds() {
        fields().that().areDeclaredInClassesThat().haveSimpleName("MemberDeleted")
                .or().areDeclaredInClassesThat().haveSimpleName("MemberTransferred")
                .should().haveRawType(UUID.class)
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void agendaAndSpacesDomainsDoNotDependOnFrameworksOrCryptography() {
        noClasses().that().resideInAnyPackage("io.github.escumartin.neocatecumenal.agenda.domain..",
                        "io.github.escumartin.neocatecumenal.spaces.domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                        "com.fasterxml..", "tools.jackson..", "javax.crypto..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void agendaDomainDoesNotImportSpaces() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.agenda.domain..")
                .should().dependOnClassesThat().resideInAPackage("io.github.escumartin.neocatecumenal.spaces..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void agendaUsesSpacesOnlyThroughItsRootPackage() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.agenda..")
                .should().dependOnClassesThat().resideInAnyPackage("io.github.escumartin.neocatecumenal.spaces.domain..",
                        "io.github.escumartin.neocatecumenal.spaces.application..",
                        "io.github.escumartin.neocatecumenal.spaces.infrastructure..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void spacesDoesNotImportAgenda() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.spaces..")
                .should().dependOnClassesThat().resideInAPackage("io.github.escumartin.neocatecumenal.agenda..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void agendaAndSpacesPersistOnlyThroughTheirPersistenceAdapters() {
        noClasses().that().resideInAnyPackage("io.github.escumartin.neocatecumenal.agenda..",
                        "io.github.escumartin.neocatecumenal.spaces..")
                .and().resideOutsideOfPackages("io.github.escumartin.neocatecumenal.agenda.infrastructure.out.persistence..",
                        "io.github.escumartin.neocatecumenal.agenda.infrastructure.out.lock..",
                        "io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence..")
                .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "org.springframework.data..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void newsDomainDoesNotDependOnFrameworks() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.news.domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                        "com.fasterxml..", "tools.jackson..")
                .check(CLASSES);
    }

    @Test
    void newsUsesIdentityAndCommunityOnlyThroughTheirRootPackages() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.news..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.github.escumartin.neocatecumenal.identity.domain..",
                        "io.github.escumartin.neocatecumenal.identity.application..",
                        "io.github.escumartin.neocatecumenal.identity.infrastructure..",
                        "io.github.escumartin.neocatecumenal.community.domain..",
                        "io.github.escumartin.neocatecumenal.community.application..",
                        "io.github.escumartin.neocatecumenal.community.infrastructure..")
                .check(CLASSES);
    }

    @Test
    void newsDoesNotDependOnOtherContexts() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.news..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.github.escumartin.neocatecumenal.agenda..",
                        "io.github.escumartin.neocatecumenal.spaces..",
                        "io.github.escumartin.neocatecumenal.groups..")
                .check(CLASSES);
    }

    @Test
    void communityDoesNotImportNews() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.community..")
                .should().dependOnClassesThat().resideInAPackage("io.github.escumartin.neocatecumenal.news..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void newsPersistsOnlyThroughItsPersistenceAdapter() {
        noClasses().that().resideInAPackage("io.github.escumartin.neocatecumenal.news..")
                .and().resideOutsideOfPackage("io.github.escumartin.neocatecumenal.news.infrastructure.out.persistence..")
                .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "org.springframework.data..")
                .check(CLASSES);
    }
}
