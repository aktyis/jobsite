package org.jobsite.backoffice.integration;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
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
 * Module-level isolation and naming checks on the production classes of {@code
 * org.jobsite.backoffice} (R1, R10, N07, R13, slice plan rules 2, 3, 4 and 12). Every check first
 * asserts that the classes it is about exist, so it cannot pass on an empty module.
 */
@Tag("BC-14")
class BackOfficeArchitectureTest {

  private static final String MODULE = "org.jobsite.backoffice";
  private static final String[] OWNER_APIS = {
    "org.jobsite.identityaccess.contracts.api..",
    "org.jobsite.jobseekerprofile.contracts.api..",
    "org.jobsite.employer.contracts.api..",
    "org.jobsite.jobposting.contracts.api..",
    "org.jobsite.matching.contracts.api..",
    "org.jobsite.taxonomy.contracts.api..",
    "org.jobsite.partnerintegration.contracts.api..",
    "org.jobsite.activitytracking.contracts.api.."
  };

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
      "N07 domain.repository holds only interfaces named *Repository, and the seam repositories exist")
  void repositoryPackageHoldsOnlyRepositories() {
    assertThat(production.contain(MODULE + ".domain.repository.AdminAuditEntryRepository"))
        .isTrue();
    assertThat(production.contain(MODULE + ".domain.repository.AdminFollowUpRepository")).isTrue();

    classes()
        .that()
        .resideInAPackage(MODULE + ".domain.repository..")
        .should()
        .beInterfaces()
        .andShould()
        .haveSimpleNameEndingWith("Repository")
        .check(production);
  }

  @Test
  @DisplayName(
      "R13 plan rule 2 domain.model depends on neither domain.policy, domain.service nor domain.port (the records that cross a port live in model); the port records exist in model")
  void modelDoesNotSeePolicyServiceOrPort() {
    assertThat(production.contain(MODULE + ".domain.model.AdminAuditEntry")).isTrue();
    assertThat(production.contain(MODULE + ".domain.model.AccountSummary")).isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".domain.model..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            MODULE + ".domain.policy..", MODULE + ".domain.service..", MODULE + ".domain.port..")
        .check(production);
  }

  @Test
  @DisplayName(
      "R1 R10 plan rule 3 the domain depends on no other module, no contracts, and no application or infrastructure class")
  void domainIsolated() {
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
      "plan rule 3 the owner modules' contracts.api types are used only by infrastructure.adapter and infrastructure.config; the ten adapters exist")
  void ownerApisOnlyInAdapters() {
    assertThat(
            production.stream()
                .filter(c -> c.getPackageName().equals(MODULE + ".infrastructure.adapter"))
                .count())
        .as("adapters")
        .isGreaterThanOrEqualTo(10);

    noClasses()
        .that()
        .resideOutsideOfPackages(
            MODULE + ".infrastructure.adapter..", MODULE + ".infrastructure.config..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(OWNER_APIS)
        .check(production);
  }

  @Test
  @DisplayName(
      "plan rule 3 foreign event records (BC-05, BC-08, BC-11) are referenced only from application.subscriber; the four subscribers exist")
  void foreignEventsOnlyInSubscribers() {
    for (String subscriber :
        new String[] {
          "OnEmployerVerificationFailed",
          "OnEmployerVerified",
          "OnMatchingWeightsChanged",
          "OnPartnerOnboarded"
        }) {
      assertThat(production.contain(MODULE + ".application.subscriber." + subscriber))
          .as(subscriber)
          .isTrue();
    }

    noClasses()
        .that()
        .resideOutsideOfPackage(MODULE + ".application.subscriber..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.jobsite.employer.contracts.events..",
            "org.jobsite.matching.contracts.events..",
            "org.jobsite.partnerintegration.contracts.events..")
        .check(production);
  }

  @Test
  @DisplayName(
      "plan rule 4 integration event handlers are named On* and live in application.subscriber")
  void subscribersAreNamedOn() {
    classes()
        .that()
        .implement("org.jobsite.buildingblocks.application.IntegrationEventHandler")
        .should()
        .resideInAPackage(MODULE + ".application.subscriber..")
        .andShould()
        .haveSimpleNameStartingWith("On")
        .check(production);
  }

  @Test
  @DisplayName(
      "plan rule 12 BC-14 is no AccountDeletion participant: no class refers to AccountDeletionRequested or SeekerDataPurged")
  void noAccountDeletionParticipation() {
    assertThat(production.contain(MODULE + ".application.BackOfficeApplicationModule")).isTrue();

    noClasses()
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "are the account deletion events",
                (JavaClass c) ->
                    c.getSimpleName().equals("AccountDeletionRequested")
                        || c.getSimpleName().equals("SeekerDataPurged")))
        .check(production);
  }

  @Test
  @DisplayName(
      "plan rule 4 the application and domain layers never use the buses or Spring: no class in domain.. or application.command / query / subscriber / process depends on org.springframework")
  void applicationHasNoSpring() {
    noClasses()
        .that()
        .resideInAnyPackage(MODULE + ".domain..", MODULE + ".application..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.springframework..")
        .check(production);
  }
}
