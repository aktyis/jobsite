package org.jobsite.jobposting.integration;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** T-BC07-I11 — shape of the published language {@code org.jobsite.jobposting.contracts}. */
@Tag("BC-07")
class ContractsArchitectureTest {

  private static final JavaClasses CONTRACTS =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("org.jobsite.jobposting.contracts");

  @Test
  @DisplayName(
      "T-BC07-I11 org.jobsite.jobposting.contracts.. depends only on java.., buildingblocks.contracts.., buildingblocks.sharedkernel.. and buildingblocks.domain.{Result, Error, ErrorKind}")
  void contractsDependencies() {
    classes()
        .that()
        .resideInAPackage("org.jobsite.jobposting.contracts..")
        .should()
        .onlyDependOnClassesThat(
            com.tngtech.archunit.base.DescribedPredicate.describe(
                "allowed contract dependencies",
                (JavaClass c) ->
                    c.isPrimitive()
                        || c.isArray()
                        || c.getPackageName().startsWith("java.")
                        || c.getPackageName().startsWith("org.jobsite.jobposting.contracts")
                        || c.getPackageName().startsWith("org.jobsite.buildingblocks.contracts")
                        || c.getPackageName().startsWith("org.jobsite.buildingblocks.sharedkernel")
                        || Set.of(
                                "org.jobsite.buildingblocks.domain.Result",
                                "org.jobsite.buildingblocks.domain.Error",
                                "org.jobsite.buildingblocks.domain.ErrorKind")
                            .contains(c.getName())
                        || c.getName().startsWith("org.jobsite.buildingblocks.domain.Result$")))
        .check(CONTRACTS);
  }

  @Test
  @DisplayName(
      "T-BC07-I11 no contracts.schema package exists; every IntegrationEvent is a record in contracts.events and uses typed IDs (no raw UUID components)")
  void eventsShape() {
    assertThat(CONTRACTS.stream().map(JavaClass::getPackageName))
        .noneMatch(p -> p.startsWith("org.jobsite.jobposting.contracts.schema"));
    noClasses()
        .that()
        .implement(IntegrationEvent.class)
        .should()
        .resideOutsideOfPackage("org.jobsite.jobposting.contracts.events")
        .check(CONTRACTS);
    long events =
        CONTRACTS.stream()
            .filter(c -> c.isAssignableTo(IntegrationEvent.class) && !c.isInterface())
            .peek(c -> {
              Class<?> type = c.reflect();
              assertThat(type.isRecord()).as(type.getName()).isTrue();
              assertThat(
                      Arrays.stream(type.getRecordComponents()).map(RecordComponent::getType))
                  .as(type.getName())
                  .doesNotContain(java.util.UUID.class);
            })
            .count();
    assertThat(events).isEqualTo(7);
  }
}
