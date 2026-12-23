package org.jobsite.partnerintegration.integration;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * T-BC08-I08 / I09 (AC-BC08-16, INV-BC08-13; XR-04, XR-22, XR-25): module-level ArchUnit checks on
 * the production classes of {@code org.jobsite.partnerintegration}, stricter than the global R10 /
 * R18 rules of {@code tests/architecture}. Every check first asserts that the classes it is about
 * exist, so it cannot pass on an empty module.
 */
@Tag("BC-08")
class PartnerIntegrationArchitectureTest {

  private static final String MODULE = "org.jobsite.partnerintegration";
  private static final String ADAPTER =
      MODULE + ".infrastructure.adapter.JobSchemaComplianceAdapter";

  /** R18 denylist (Foundations §4, FND-Q13), compared case-insensitively. */
  private static final Set<String> PII =
      Set.of(
          "name",
          "firstname",
          "lastname",
          "fullname",
          "email",
          "emailaddress",
          "phone",
          "mobile",
          "mobilenumber",
          "address",
          "nationalid",
          "idnumber",
          "dateofbirth",
          "birthdate",
          "cvtext",
          "resumetext",
          "password");

  private static JavaClasses production;

  @BeforeAll
  static void importModule() {
    // Gradle writes to out/<project>/ here (settings.gradle.kts), which the predefined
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

  private static boolean isAdapterOrNested(JavaClass c) {
    return c.getName().equals(ADAPTER) || c.getName().startsWith(ADAPTER + "$");
  }

  @Test
  @DisplayName(
      "T-BC08-I08 AC-BC08-16 INV-BC08-13 no partner-integration class depends on org.jobsite.jobposting.. except infrastructure.adapter.JobSchemaComplianceAdapter, which does (the only BC-07 seam)")
  void onlyTheAdapterSeesBc07() {
    assertThat(production.contain(ADAPTER)).as("adapter class present").isTrue();
    assertThat(
            production.get(ADAPTER).getDirectDependenciesFromSelf().stream()
                .anyMatch(
                    d -> d.getTargetClass().getPackageName().startsWith("org.jobsite.jobposting")))
        .as("the adapter is the BC-07 seam")
        .isTrue();

    noClasses()
        .that(
            DescribedPredicate.describe(
                "are not the JobSchemaComplianceAdapter", c -> !isAdapterOrNested(c)))
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.jobsite.jobposting..")
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC08-I08 INV-BC08-13 R1 the domain depends on no other module and not on its own contracts")
  void domainIsolated() {
    assertThat(production.contain(MODULE + ".domain.model.PartnerJobSite")).isTrue();

    noClasses()
        .that()
        .resideInAPackage(MODULE + ".domain..")
        .should()
        .dependOnClassesThat(
            DescribedPredicate.describe(
                "belong to another module or to partner-integration contracts",
                c ->
                    (c.getPackageName().startsWith("org.jobsite.")
                            && !c.getPackageName().startsWith("org.jobsite.buildingblocks")
                            && !c.getPackageName().startsWith(MODULE))
                        || c.getPackageName().startsWith(MODULE + ".contracts")))
        .check(production);
  }

  @Test
  @DisplayName(
      "T-BC08-I08 XR-22 contracts depend only on the JDK, buildingblocks.contracts, buildingblocks.sharedkernel.. and buildingblocks.domain.{Result, Error, ErrorKind}; event records live in contracts.events")
  void contractsDependencies() {
    assertThat(production.contain(JobImportedFromPartner.class.getName())).isTrue();
    assertThat(
            production.contain(
                MODULE + ".infrastructure.config.PartnerIntegrationModuleConfiguration"))
        .as("module wired")
        .isTrue();

    classes()
        .that()
        .resideInAPackage(MODULE + ".contracts..")
        .should()
        .onlyDependOnClassesThat(
            DescribedPredicate.describe(
                "are JDK, own contracts, kernel contracts/sharedkernel or Result/Error/ErrorKind",
                c ->
                    c.getPackageName().startsWith("java.")
                        || c.getPackageName().startsWith(MODULE + ".contracts")
                        || c.getPackageName().startsWith("org.jobsite.buildingblocks.contracts")
                        || c.getPackageName().startsWith("org.jobsite.buildingblocks.sharedkernel")
                        || Set.of(
                                "org.jobsite.buildingblocks.domain.Result",
                                "org.jobsite.buildingblocks.domain.Result$Success",
                                "org.jobsite.buildingblocks.domain.Result$Failure",
                                "org.jobsite.buildingblocks.domain.Error",
                                "org.jobsite.buildingblocks.domain.ErrorKind")
                            .contains(c.getName())))
        .check(production);

    classes()
        .that()
        .areAssignableTo(IntegrationEvent.class)
        .and()
        .areNotInterfaces()
        .and()
        .resideInAPackage(MODULE + "..")
        .should()
        .resideInAPackage(MODULE + ".contracts.events")
        .check(production);
  }

  private static void walk(Class<?> type, String path, Set<Class<?>> seen, List<String> hits) {
    if (!type.isRecord() || !seen.add(type)) {
      return;
    }
    for (RecordComponent rc : type.getRecordComponents()) {
      String p = path + "." + rc.getName();
      if (PII.contains(rc.getName().toLowerCase(Locale.ROOT))) {
        hits.add(p);
      }
      walk(rc.getType(), p, seen, hits);
    }
  }

  @Test
  @DisplayName(
      "T-BC08-I09 AC-BC08-16 XR-25 R18 on contracts.events: no (nested) record component of the module's events has a personal-data name; PartnerOnboarded.organizationName passes; the check sees every event the module publishes")
  void noPersonalDataComponents() {
    List<JavaClass> events =
        production.stream()
            .filter(c -> c.isAssignableTo(IntegrationEvent.class) && !c.isInterface())
            .toList();
    assertThat(events)
        .extracting(JavaClass::getName)
        .containsExactlyInAnyOrder(
            PartnerOnboarded.class.getName(), JobImportedFromPartner.class.getName());
    assertThat(production.contain(MODULE + ".application.PartnerIntegrationApplicationModule"))
        .as("module application present")
        .isTrue();

    List<String> hits = new ArrayList<>();
    for (JavaClass e : events) {
      walk(e.reflect(), e.getSimpleName(), new HashSet<>(), hits);
    }

    assertThat(hits).isEmpty();
    assertThat(PartnerOnboarded.class.getRecordComponents())
        .extracting(RecordComponent::getName)
        .contains("organizationName");
  }
}
