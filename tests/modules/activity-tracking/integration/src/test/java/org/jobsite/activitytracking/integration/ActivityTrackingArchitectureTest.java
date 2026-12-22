package org.jobsite.activitytracking.integration;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * T-BC10-I08 (AC-BC10-14; R10, R16, R1): module-level ArchUnit checks on the production classes of
 * {@code org.jobsite.activitytracking}, stricter than the global rules of {@code
 * tests/architecture}. Every check first asserts that the classes it is about exist, so it cannot
 * pass on an empty module.
 */
@Tag("BC-10")
class ActivityTrackingArchitectureTest {

  private static final String MODULE = "org.jobsite.activitytracking";
  private static final String BC04_EVENTS = "org.jobsite.jobseekerprofile.contracts.events";

  private static JavaClasses production;

  @BeforeAll
  static void importModule() {
    // Gradle writes to out/<project>/ (settings.gradle.kts), which the predefined
    // DO_NOT_INCLUDE_TESTS pattern does not know, so test classes are excluded by location and
    // by the test packages of this suite.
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

  private static boolean inSubscriberOrInfrastructure(JavaClass c) {
    return c.getPackageName().startsWith(MODULE + ".application.subscriber")
        || c.getPackageName().startsWith(MODULE + ".infrastructure");
  }

  @Test
  @DisplayName(
      "T-BC10-I08 AC-BC10-14 R16 no class named SeekerDataPurged or PurgeContext is declared in org.jobsite.activitytracking..; the BC-04 records are the only ones")
  void noOwnSeekerDataPurged() {
    assertThat(production.contain(MODULE + ".domain.model.ActivityRecord"))
        .as("module classes present")
        .isTrue();

    List<String> names =
        production.stream()
            .map(JavaClass::getSimpleName)
            .map(n -> n.replaceAll(".*\\$", ""))
            .toList();

    assertThat(names).doesNotContain("SeekerDataPurged", "PurgeContext");
  }

  @Test
  @DisplayName(
      "T-BC10-I08 R10 R16 BC-04 contracts.events are used only from application.subscriber and infrastructure (the #8 subscriber builds BC-04's SeekerDataPurged); domain, other application packages and api do not depend on them")
  void bc04EventsOnlyInSubscribersAndInfrastructure() {
    assertThat(
            production.stream()
                .anyMatch(c -> c.getPackageName().equals(MODULE + ".application.subscriber")))
        .as("subscribers present")
        .isTrue();
    assertThat(
            production.stream()
                .filter(this::inSubscribers)
                .flatMap(c -> c.getDirectDependenciesFromSelf().stream())
                .anyMatch(d -> d.getTargetClass().getPackageName().equals(BC04_EVENTS)))
        .as("the subscribers do consume BC-04 events")
        .isTrue();

    noClasses()
        .that(
            DescribedPredicate.describe(
                "are not subscribers or infrastructure",
                c -> c.getPackageName().startsWith(MODULE) && !inSubscriberOrInfrastructure(c)))
        .should()
        .dependOnClassesThat()
        .resideInAPackage(BC04_EVENTS)
        .check(production);
  }

  private boolean inSubscribers(JavaClass c) {
    return c.getPackageName().startsWith(MODULE + ".application.subscriber");
  }

  @Test
  @DisplayName(
      "T-BC10-I08 slice plan rule 3 R1 R10 other modules' contracts.events (BC-01, 05, 07, 08, 11, 12, 13) are imported only by application.subscriber and infrastructure; the domain depends on no other module and on none of its own contracts")
  void otherModulesEventsOnlyInSubscribers() {
    assertThat(production.contain(MODULE + ".domain.model.ActivityRecord")).isTrue();

    noClasses()
        .that(
            DescribedPredicate.describe(
                "are not subscribers or infrastructure",
                c -> c.getPackageName().startsWith(MODULE) && !inSubscriberOrInfrastructure(c)))
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "are events of another module",
                c ->
                    c.getPackageName().startsWith("org.jobsite.")
                        && c.getPackageName().endsWith(".contracts.events")
                        && !c.getPackageName().startsWith(MODULE)))
        .check(production);

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".domain..")
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "belong to another module or to activity-tracking contracts",
                c ->
                    (c.getPackageName().startsWith("org.jobsite.")
                            && !c.getPackageName().startsWith("org.jobsite.buildingblocks")
                            && !c.getPackageName().startsWith(MODULE))
                        || c.getPackageName().startsWith(MODULE + ".contracts")))
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC10-I08 XR-22 XR-23 BehaviorSignalRecorded lives in contracts.events and uses the kernel typed ids; nothing else of the module publishes an event of its own")
  void contractShape() {
    assertThat(production.contain(MODULE + ".contracts.events.BehaviorSignalRecorded")).isTrue();
    JavaClass signal = production.get(MODULE + ".contracts.events.BehaviorSignalRecorded");
    assertThat(
            signal.getDirectDependenciesFromSelf().stream().map(d -> d.getTargetClass().getName()))
        .contains(
            "org.jobsite.buildingblocks.sharedkernel.JobSeekerId",
            "org.jobsite.buildingblocks.sharedkernel.JobPostingId");
    assertThat(
            production.stream()
                .filter(c ->
                    c.isAssignableTo("org.jobsite.buildingblocks.contracts.IntegrationEvent")
                        && !c.isInterface())
                .map(JavaClass::getName))
        .containsExactly(MODULE + ".contracts.events.BehaviorSignalRecorded");
  }
}
