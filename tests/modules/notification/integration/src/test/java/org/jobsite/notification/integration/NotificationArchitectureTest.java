package org.jobsite.notification.integration;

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
 * Module-level isolation checks on the production classes of {@code org.jobsite.notification} (R1,
 * R10, XR-22, slice plan rules 2 and 3). Every check first asserts that the classes it is about
 * exist, so it cannot pass on an empty module.
 */
@Tag("BC-15")
class NotificationArchitectureTest {

  private static final String MODULE = "org.jobsite.notification";
  private static final String[] FOREIGN_EVENTS = {
    "org.jobsite.identityaccess.contracts.events..",
    "org.jobsite.jobseekerprofile.contracts.events..",
    "org.jobsite.cvjobanalysis.contracts.events..",
    "org.jobsite.matching.contracts.events..",
    "org.jobsite.employer.contracts.events..",
    "org.jobsite.jobposting.contracts.events..",
    "org.jobsite.jobdiscovery.contracts.events..",
    "org.jobsite.applicationtracking.contracts.events.."
  };
  private static final String[] FOREIGN_APIS = {
    "org.jobsite.identityaccess.contracts.api..",
    "org.jobsite.employer.contracts.api..",
    "org.jobsite.jobposting.contracts.api.."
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
      "R1 the domain depends on no other module, no contracts and no infrastructure or application class")
  void domainIsolated() {
    assertThat(production.contain(MODULE + ".domain.model.Delivery")).isTrue();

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
      "slice plan rule 3 the foreign event records of the 25 consumed events are referenced only from application.subscriber: not from the domain, application.command / query / process, infrastructure or api")
  void foreignEventsOnlyInSubscribers() {
    assertThat(production.contain(MODULE + ".application.subscriber.OnMatchGenerated")).isTrue();

    noClasses()
        .that(
            DescribedPredicate.describe(
                "are not in application.subscriber",
                (JavaClass c) ->
                    !c.getPackageName().startsWith(MODULE + ".application.subscriber")))
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(FOREIGN_EVENTS)
        .check(production);
  }

  @Test
  @DisplayName(
      "XR-22 slice plan rule 3 the foreign contracts.api types (BC-01 ContactLookup, BC-05 EmployerMembershipReader, BC-07 JobPostingReader) are used by neither domain, application nor api; only infrastructure (the adapters and the configuration that builds them) sees them")
  void foreignApisOnlyInInfrastructure() {
    assertThat(
            production.contain(MODULE + ".infrastructure.config.NotificationModuleConfiguration"))
        .isTrue();

    noClasses()
        .that()
        .resideInAnyPackage(MODULE + ".domain..", MODULE + ".application..", MODULE + ".api..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(FOREIGN_APIS)
        .check(production);
  }

  @Test
  @DisplayName(
      "slice plan rule 2 domain.repository holds only *Repository interfaces (arch N07) and domain.model depends on no domain.port, domain.service or domain.policy class (R13)")
  void layoutRules() {
    assertThat(production.contain(MODULE + ".domain.repository.DeliveryRepository")).isTrue();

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

  @Test
  @DisplayName(
      "plan rule 9 the real provider client stays behind the port: no class outside infrastructure depends on an infrastructure class, and no class of application or domain depends on java.net.http, javax.mail, jakarta.mail or org.springframework.mail")
  void noProviderSdkInApplication() {
    assertThat(production.contain(MODULE + ".application.NotificationApplicationModule")).isTrue();

    noClasses()
        .that()
        .resideInAnyPackage(MODULE + ".domain..", MODULE + ".application..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "java.net.http..", "javax.mail..", "jakarta.mail..", "org.springframework.mail..")
        .check(production);
    noClasses()
        .that()
        .resideOutsideOfPackage(MODULE + ".infrastructure..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(MODULE + ".infrastructure..")
        .check(production);
  }
}
