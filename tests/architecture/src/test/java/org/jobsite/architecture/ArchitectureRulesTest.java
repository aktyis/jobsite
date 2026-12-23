package org.jobsite.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.architecture.rules.JobSiteRules;
import org.jobsite.architecture.rules.ProductionClasses;
import org.jobsite.architecture.rules.RepoRoot;
import org.jobsite.architecture.rules.Scope;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Foundations §3, §4 and §5 class rules against the production classes of every project under
 * {@code src/} (all modules below {@code org.jobsite}, kernel and host). One test per rule, named
 * {@code <ID>_<short_name>} (Foundations §4).
 */
@DisplayName("Architecture rules on production code (Foundations §3, §4, §5)")
class ArchitectureRulesTest {

  private static JobSiteRules rules;
  private static JavaClasses production;

  @BeforeAll
  static void importProduction() {
    Scope scope = Scope.production(RepoRoot.get());
    rules = new JobSiteRules(scope);
    production = ProductionClasses.get(scope);
  }

  @Test
  @DisplayName("import sees production classes (host) and no test or fixture classes")
  void import_contains_production_classes_only() {
    Set<String> names =
        production.stream().map(JavaClass::getName).collect(Collectors.toUnmodifiableSet());
    assertThat(names).contains("org.jobsite.host.JobSiteApplication");
    assertThat(names)
        .noneMatch(n -> n.startsWith("org.jobsite.architecture."))
        .noneMatch(n -> n.startsWith("org.jobsite.archfixture."));
  }

  @Test
  @DisplayName("every rule ID of JobSiteRules.all() has a test method here")
  void every_rule_has_a_test_method() {
    Set<String> methodPrefixes =
        Arrays.stream(getClass().getDeclaredMethods())
            .map(Method::getName)
            .filter(n -> n.contains("_"))
            .map(n -> n.substring(0, n.indexOf('_')))
            .collect(Collectors.toSet());
    assertThat(methodPrefixes).containsAll(rules.all().keySet());
  }

  // ---------------------------------------------------------------- §4 layer rules

  @Test
  void R01_domain_is_pure() {
    rules.r01DomainIsPure().check(production);
  }

  @Test
  void R02_application_is_framework_free() {
    rules.r02ApplicationIsFrameworkFree().check(production);
  }

  @Test
  void R03_contracts_depend_on_jdk_and_kernel_allow_list() {
    rules.r03ContractsDependOnJdkAndKernelAllowList().check(production);
  }

  @Test
  void R04_dependency_direction() {
    rules.r04DependencyDirection().check(production);
  }

  @Test
  void R05_no_domain_leak_through_api() {
    rules.r05NoDomainLeakThroughApi().check(production);
  }

  @Test
  void R06_persistence_only_in_infrastructure() {
    rules.r06PersistenceOnlyInInfrastructure().check(production);
  }

  @Test
  void R07_no_spring_in_domain_or_contracts() {
    rules.r07NoSpringInDomainOrContracts().check(production);
  }

  @Test
  void R08_no_ambient_time_or_randomness() {
    rules.r08NoAmbientTimeOrRandomness().check(production);
  }

  // ---------------------------------------------------------------- §4 module boundary rules

  @Test
  void R09_contracts_only_coupling() {
    rules.r09ContractsOnlyCoupling().check(production);
  }

  @Test
  void R10_where_other_contracts_may_be_used() {
    rules.r10WhereOtherContractsMayBeUsed().check(production);
  }

  @Test
  void R11_host_is_only_composition_root() {
    rules.r11HostIsOnlyCompositionRoot().check(production);
  }

  @Test
  void R12_kernel_does_not_know_modules() {
    rules.r12KernelDoesNotKnowModules().check(production);
  }

  @Test
  void R13_no_package_cycles() {
    rules.r13NoPackageCycles().check(production);
  }

  // ---------------------------------------------------------------- §4 shape rules

  @Test
  void R14_value_objects_and_events_are_records() {
    rules.r14ValueObjectsAndEventsAreRecords().check(production);
  }

  @Test
  void R15_typed_ids() {
    rules.r15TypedIds().check(production);
  }

  @Test
  void R16_integration_events_well_formed() {
    rules.r16IntegrationEventsWellFormed().check(production);
  }

  @Test
  void R17_controllers() {
    rules.r17Controllers().check(production);
  }

  @Test
  void R18_no_personal_data_in_events() {
    rules.r18NoPersonalDataInEvents().check(production);
  }

  @Test
  void R19_jpa_mapping_stays_in_schema() {
    rules.r19JpaMappingStaysInSchema().check(production);
  }

  @Test
  void R20_no_field_injection() {
    rules.r20NoFieldInjection().check(production);
  }

  @Test
  void R21_handlers_live_in_application() {
    rules.r21HandlersLiveInApplication().check(production);
  }

  @Test
  void R25_shared_types_defined_once() {
    rules.r25SharedTypesDefinedOnce().check(production);
  }

  @Test
  void R26_staff_only_contracts_only_from_back_office() {
    rules.r26StaffOnlyContractsOnlyFromBackOffice().check(production);
  }

  // ---------------------------------------------------------------- §3 naming

  @Test
  void N01_package_structure() {
    rules.n01PackageStructure().check(production);
  }

  @Test
  void N02_domain_events_in_domain_event() {
    rules.n02DomainEventsInDomainEvent().check(production);
  }

  @Test
  void N03_handler_names() {
    rules.n03HandlerNames().check(production);
  }

  @Test
  void N04_commands_and_queries_are_records() {
    rules.n04CommandsAndQueriesAreRecords().check(production);
  }

  @Test
  void N05_jpa_entity_names() {
    rules.n05JpaEntityNames().check(production);
  }

  @Test
  void N06_rest_dtos() {
    rules.n06RestDtos().check(production);
  }

  @Test
  void N07_repositories() {
    rules.n07Repositories().check(production);
  }

  // ---------------------------------------------------------------- §3.4 time, kernel

  @Test
  void S34a_no_legacy_or_zoned_time_types() {
    rules.s34aNoLegacyOrZonedTimeTypes().check(production);
  }

  @Test
  void S34b_only_domain_services_hold_a_clock_in_domain() {
    rules.s34bOnlyDomainServicesHoldAClockInDomain().check(production);
  }

  @Test
  void K01_kernel_is_jdk_only() {
    rules.k01KernelIsJdkOnly().check(production);
  }

  @Test
  void K02_no_production_dependency_on_testing_fixtures() {
    rules.k02NoProductionDependencyOnTestingFixtures().check(production);
  }
}
