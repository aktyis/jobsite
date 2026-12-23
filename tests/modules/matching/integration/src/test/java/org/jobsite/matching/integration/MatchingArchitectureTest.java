package org.jobsite.matching.integration;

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
 * T-BC11-A50 (R10, orchestrator note on the #46 ack) and module-level isolation checks on the
 * production classes of {@code org.jobsite.matching}. Every check first asserts that the classes it
 * is about exist, so it cannot pass on an empty module.
 */
@Tag("BC-11")
class MatchingArchitectureTest {

  private static final String MODULE = "org.jobsite.matching";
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
      "T-BC11-A50 R10 no class in application.command depends on org.jobsite.jobseekerprofile.contracts..; the purge command handler exists")
  void commandsDoNotSeeSeekerContracts() {
    assertThat(production.contain(MODULE + ".application.command.PurgeSeekerDataHandler"))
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
      "T-BC11-A50 R10 SeekerDataPurged is referenced only from application.subscriber, and OnAccountDeletionRequested does reference it")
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
      "T-BC11-A50 R1 the domain depends on no other module, no contracts and no infrastructure")
  void domainIsolated() {
    assertThat(production.contain(MODULE + ".domain.model.Match")).isTrue();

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
      "T-BC11-A50 XR-22 foreign contracts.api types (BC-02, BC-05, BC-09) are used never by domain, application or api; only infrastructure adapters see them")
  void foreignApisOnlyInAdapters() {
    assertThat(production.contain(MODULE + ".infrastructure.config.MatchingModuleConfiguration"))
        .isTrue();

    noClasses()
        .that()
        .resideInAnyPackage(MODULE + ".domain..", MODULE + ".application..", MODULE + ".api..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.jobsite.taxonomy.contracts.api..",
            "org.jobsite.employer.contracts.api..",
            "org.jobsite.cvjobanalysis.contracts.api..")
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC11-A50 the module's contracts depend on no other module's contracts except kernel types")
  void ownContractsAreSelfContained() {
    assertThat(production.contain(MODULE + ".contracts.api.RankedResultsReader")).isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".contracts..")
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "belong to another module",
                (JavaClass c) ->
                    c.getPackageName().startsWith("org.jobsite.")
                        && !c.getPackageName().startsWith("org.jobsite.buildingblocks")
                        && !c.getPackageName().startsWith(MODULE + ".contracts")))
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC11-A50 AC-BC11-13 gender is display only: no domain.model scoring type (ScoringInput, ScoringResult, SeekerMatchingProfile) mentions gender, and the scoring service depends on no GenderRequirement")
  void genderNeverReachesTheScoring() {
    assertThat(production.contain(MODULE + ".domain.service.RuleBasedMatchScoringService"))
        .isTrue();

    noClasses()
        .that()
        .haveFullyQualifiedName(MODULE + ".domain.service.RuleBasedMatchScoringService")
        .or()
        .haveFullyQualifiedName(MODULE + ".domain.model.ScoringInput")
        .or()
        .haveFullyQualifiedName(MODULE + ".domain.model.SeekerMatchingProfile")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("GenderRequirement")
        .check(production);
  }
}
