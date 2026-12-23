package org.jobsite.applicationtracking.integration;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Module-level isolation checks on the production classes of {@code
 * org.jobsite.applicationtracking} (R1, R10, XR-22, slice plan rules 2 and 3, T-BC13-A15 / A27
 * guard). Every check first asserts that the classes it is about exist, so it cannot pass on an
 * empty module.
 */
@Tag("BC-13")
class ApplicationTrackingArchitectureTest {

  private static final String MODULE = "org.jobsite.applicationtracking";
  private static final String SEEKER_CONTRACTS = "org.jobsite.jobseekerprofile.contracts..";
  private static final String PURGED =
      "org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged";

  private static JavaClasses production;

  @BeforeAll
  static void importModule() {
    ImportOption productionOnly =
        location ->
            !location.contains("/classes/java/test/")
                && !location.contains("/test-classes/")
                && !location.contains("/tests/modules/");
    production =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(productionOnly)
            .importPackages(MODULE)
            .that(
                DescribedPredicate.describe(
                    "are not test classes",
                    c ->
                        !c.getPackageName().startsWith(MODULE + ".integration")
                            && !c.getPackageName().startsWith(MODULE + ".acceptance")));
  }

  @Test
  @DisplayName(
      "R10 INV-BC13-11 no class in application.command depends on org.jobsite.jobseekerprofile.contracts..; the purge command handler exists")
  void commandsDoNotSeeSeekerContracts() {
    assertThat(production.contain(MODULE + ".application.command.PurgeApplicantDataHandler"))
        .as("handler present")
        .isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".application.command..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(SEEKER_CONTRACTS)
        .check(production);
  }

  @Test
  @DisplayName(
      "R10 SeekerDataPurged is referenced only from application.subscriber, and OnAccountDeletionRequested does reference it")
  void purgeAckIsBuiltOnlyInTheSubscriber() {
    assertThat(production.contain(MODULE + ".application.subscriber.OnAccountDeletionRequested"))
        .as("subscriber present")
        .isTrue();
    assertThat(
            production
                .get(MODULE + ".application.subscriber.OnAccountDeletionRequested")
                .getDirectDependenciesFromSelf()
                .stream()
                .anyMatch(d -> d.getTargetClass().getName().equals(PURGED)))
        .as("the ack is built in the subscriber")
        .isTrue();

    noClasses()
        .that(
            DescribedPredicate.describe(
                "are not in application.subscriber",
                (JavaClass c) ->
                    !c.getPackageName().startsWith(MODULE + ".application.subscriber")))
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "are SeekerDataPurged", (JavaClass c) -> c.getName().equals(PURGED)))
        .check(production);
  }

  @Test
  @DisplayName(
      "R1 the domain depends on no other module, no contracts and no infrastructure or application class")
  void domainIsolated() {
    assertThat(production.contain(MODULE + ".domain.model.Application")).isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".domain..")
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "belong to another module, to the module's contracts, application or infrastructure",
                (JavaClass c) ->
                    (c.getPackageName().startsWith("org.jobsite.")
                            && !c.getPackageName().startsWith("org.jobsite.buildingblocks")
                            && !c.getPackageName().startsWith(MODULE + ".domain"))
                        || c.getPackageName()
                            .startsWith("org.jobsite.buildingblocks.infrastructure")
                        || c.getPackageName().startsWith("org.jobsite.buildingblocks.application")))
        .check(production);
  }

  @Test
  @DisplayName(
      "XR-22 slice plan rule 3 the foreign contracts.api types (BC-03, BC-04, BC-05, BC-07) are used by neither domain, application nor api; only infrastructure (adapters and the configuration that builds them) sees them")
  void foreignApisOnlyInInfrastructure() {
    assertThat(
            production.contain(
                MODULE + ".infrastructure.config.ApplicationTrackingModuleConfiguration"))
        .isTrue();

    noClasses()
        .that()
        .resideInAnyPackage(MODULE + ".domain..", MODULE + ".application..", MODULE + ".api..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.jobsite.jobposting.contracts.api..",
            "org.jobsite.jobseekerprofile.contracts.api..",
            "org.jobsite.employer.contracts.api..",
            "org.jobsite.documentlanguage.contracts.api..")
        .check(production);
  }

  @Test
  @DisplayName(
      "slice plan rule 3 foreign event records (BC-04, BC-07) are referenced only from application.subscriber; the domain and application.command / query do not see them")
  void foreignEventsOnlyInSubscribers() {
    assertThat(production.contain(MODULE + ".application.subscriber.OnJobExpired")).isTrue();

    noClasses()
        .that(
            DescribedPredicate.describe(
                "are not in application.subscriber",
                (JavaClass c) ->
                    !c.getPackageName().startsWith(MODULE + ".application.subscriber")))
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.jobsite.jobposting.contracts.events..",
            "org.jobsite.jobseekerprofile.contracts.events..")
        .check(production);
  }

  @Test
  @DisplayName(
      "slice plan rule 2 domain.repository holds only *Repository interfaces (arch N07) and domain.model depends on no domain.port, domain.service or domain.policy class (R13)")
  void layoutRules() {
    assertThat(production.contain(MODULE + ".domain.repository.ApplicationRepository")).isTrue();

    assertThat(
            production.stream()
                .filter(c -> c.getPackageName().equals(MODULE + ".domain.repository"))
                .filter(c -> !c.getSimpleName().endsWith("Repository"))
                .map(JavaClass::getName)
                .toList())
        .isEmpty();
    noClasses()
        .that()
        .resideInAPackage(MODULE + ".domain.model..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            MODULE + ".domain.port..", MODULE + ".domain.service..", MODULE + ".domain.policy..")
        .check(production);
  }
}
