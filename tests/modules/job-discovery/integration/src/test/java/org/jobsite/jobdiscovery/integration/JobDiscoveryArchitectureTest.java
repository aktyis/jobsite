package org.jobsite.jobdiscovery.integration;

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
 * T-BC12-I10 and the module-isolation checks on the production classes of {@code
 * org.jobsite.jobdiscovery}. Every check first asserts that the classes it is about exist, so it
 * cannot pass on an empty module.
 */
@Tag("BC-12")
class JobDiscoveryArchitectureTest {

  private static final String MODULE = "org.jobsite.jobdiscovery";
  private static final String PURGED =
      "org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged";
  private static final String PURGE_CONTEXT =
      "org.jobsite.jobseekerprofile.contracts.events.PurgeContext";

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
      "T-BC12-I10 no class named SeekerDataPurged is defined in org.jobsite.jobdiscovery..")
  void noOwnPurgeEvent() {
    assertThat(
            production.contain(MODULE + ".infrastructure.config.JobDiscoveryModuleConfiguration"))
        .as("module present")
        .isTrue();

    classes()
        .that()
        .resideInAPackage(MODULE + "..")
        .should()
        .haveSimpleNameNotEndingWith("SeekerDataPurged")
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC12-I10 published events live in contracts.events and there is no contracts.api package")
  void contractsShape() {
    for (String event :
        new String[] {
          "JobSearched", "JobViewed", "JobSaved", "SearchSaved", "SavedSearchMatched"
        }) {
      assertThat(production.contain(MODULE + ".contracts.events." + event)).as(event).isTrue();
    }

    assertThat(production.stream().map(JavaClass::getPackageName))
        .noneMatch(p -> p.startsWith(MODULE + ".contracts.api"));
  }

  @Test
  @DisplayName("T-BC12-I10 no dependency on org.jobsite.identityaccess..")
  void noIdentityAccessDependency() {
    assertThat(production.contain(MODULE + ".domain.model.SavedSearch")).isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + "..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.jobsite.identityaccess..")
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC12-I10 / AC-BC12-41 SearchCriteriaPayload is flat: it references no kernel value object")
  void criteriaPayloadIsFlat() {
    String payload = MODULE + ".contracts.events.SearchCriteriaPayload";
    assertThat(production.contain(payload)).isTrue();

    noClasses()
        .that()
        .haveFullyQualifiedName(payload)
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("org.jobsite.buildingblocks.sharedkernel..")
        .orShould()
        .dependOnClassesThat()
        .resideInAnyPackage(MODULE + ".domain..")
        .check(production);
  }

  @Test
  @DisplayName(
      "R10 SeekerDataPurged and PurgeContext are referenced only from application.subscriber, and"
          + " OnAccountDeletionRequested does reference SeekerDataPurged")
  void purgeAckIsBuiltOnlyInTheSubscriber() {
    String subscriber = MODULE + ".application.subscriber.OnAccountDeletionRequested";
    assertThat(production.contain(subscriber)).as("subscriber present").isTrue();
    assertThat(
            production.get(subscriber).getDirectDependenciesFromSelf().stream()
                .anyMatch(d -> d.getTargetClass().getName().equals(PURGED)))
        .as("the acknowledgement is built in the subscriber")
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
                "are SeekerDataPurged or PurgeContext",
                (JavaClass c) -> c.getName().equals(PURGED) || c.getName().equals(PURGE_CONTEXT)))
        .check(production);
  }

  @Test
  @DisplayName(
      "R1 the domain depends on no other module, no contracts, no application, no infrastructure and no OpenSearch client")
  void domainIsolated() {
    assertThat(production.contain(MODULE + ".domain.model.SavedSearch")).isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".domain..")
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "belong to another module, the module's contracts, application or infrastructure, or"
                    + " are OpenSearch types",
                (JavaClass c) ->
                    (c.getPackageName().startsWith("org.jobsite.")
                            && !c.getPackageName().startsWith("org.jobsite.buildingblocks")
                            && !c.getPackageName().startsWith(MODULE + ".domain"))
                        || c.getPackageName()
                            .startsWith("org.jobsite.buildingblocks.infrastructure")
                        || c.getPackageName().startsWith("org.jobsite.buildingblocks.application")
                        || c.getPackageName().startsWith("org.opensearch")))
        .check(production);
  }

  @Test
  @DisplayName(
      "XR-22 / K-42 foreign contracts.api types and the OpenSearch client are used only by infrastructure;"
          + " query handlers publish nothing")
  void foreignApisOnlyInAdapters() {
    assertThat(
            production.contain(MODULE + ".infrastructure.config.JobDiscoveryModuleConfiguration"))
        .isTrue();

    noClasses()
        .that()
        .resideInAnyPackage(MODULE + ".domain..", MODULE + ".application..", MODULE + ".api..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.jobsite.taxonomy.contracts.api..",
            "org.jobsite.employer.contracts.api..",
            "org.jobsite.jobposting.contracts.api..",
            "org.jobsite.matching.contracts.api..",
            "org.jobsite.cvjobanalysis.contracts.api..",
            "org.jobsite.content.contracts.api..",
            "org.jobsite.documentlanguage.contracts.api..",
            "org.opensearch..")
        .check(production);
    noClasses()
        .that()
        .resideInAPackage(MODULE + ".application.query..")
        .should()
        .dependOnClassesThat()
        .haveFullyQualifiedName("org.jobsite.buildingblocks.application.EventPublisher")
        .check(production);
  }
}
