package org.jobsite.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.EvaluationResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jobsite.architecture.rules.JobSiteRules;
import org.jobsite.architecture.rules.Scope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Negative tests (Foundations §4 "each rule MUST have a deliberately broken sample"): every rule
 * reports a violation for each of its deliberately broken fixture classes in {@code
 * org.jobsite.archfixture.broken} / {@code brokenkernel}. Kept permanently: they prove the rules
 * bite.
 */
@DisplayName("Broken fixture: every rule reports its deliberate violations")
class BrokenSampleTest {

  private static final JavaClasses BROKEN = Fixtures.brokenClasses();
  private static final String A = Fixtures.ROOT + ".broken.alpha.";
  private static final String BK = Fixtures.ROOT + ".brokenkernel.";

  /** Rules judged with the broken kernel scope instead of the broken module scope. */
  private static final Set<String> KERNEL_SCOPED = Set.of("R12", "K01");

  /** Rule ID -> fixture classes (or message fragments) that must appear in the failure report. */
  private static final Map<String, List<String>> EXPECTED =
      Map.ofEntries(
          Map.entry(
              "R01",
              List.of(
                  A + "domain.model.DomainUsesOwnContracts",
                  A + "domain.model.DomainUsesApplication")),
          Map.entry("R02", List.of(A + "application.command.ApplicationUsesJackson")),
          Map.entry(
              "R03",
              List.of(
                  A + "contracts.api.ContractsUseKernelEntity",
                  A + "contracts.api.ContractsUseOtherContracts")),
          Map.entry(
              "R04",
              List.of(
                  A + "api.ApiUsesInfrastructure",
                  A + "infrastructure.adapter.InfrastructureUsesApi",
                  A + "domain.model.DomainUsesApplication")),
          Map.entry("R05", List.of(A + "api.ApiUsesAggregate", A + "api.ApiUsesRepository")),
          Map.entry(
              "R06",
              List.of(
                  A + "application.command.ApplicationUsesJdbc",
                  A + "application.testing.ModuleTestingLookAlike")),
          Map.entry(
              "R07",
              List.of(
                  A + "domain.service.SpringDomainService",
                  A + "contracts.api.JakartaAnnotatedContract")),
          Map.entry(
              "R08",
              List.of(
                  A + "domain.service.AmbientClockService.now()",
                  A + "domain.service.AmbientClockService.id()",
                  A + "domain.service.AmbientClockService.zoned()",
                  A + "domain.service.AmbientClockService.lazy()",
                  A + "application.query.UsesLegacyDate")),
          Map.entry("R09", List.of(A + "infrastructure.adapter.UsesOtherModuleDomain")),
          Map.entry(
              "R10",
              List.of(
                  A + "application.command.UsesOtherContractsApi",
                  A + "infrastructure.config.ConfigUsesOtherApi",
                  A + "application.command.UsesOtherEventsOutsideSubscriber",
                  A + "domain.policy.DomainUsesOtherEvents")),
          Map.entry(
              "R11",
              List.of(
                  A + "infrastructure.adapter.MainInModule declares main",
                  A + "infrastructure.config.BootAppInModule is @SpringBootApplication",
                  A + "application.ApplicationConfiguration is (meta-)annotated @Configuration",
                  A + "infrastructure.adapter.UsesHost",
                  A + "application.testing.ModuleTestingLookAlike is (meta-)annotated")),
          Map.entry("R12", List.of(BK + "contracts.KernelKnowsModule")),
          Map.entry(
              "R13",
              List.of(
                  A + "domain.model.CycleA",
                  A + "domain.policy.CycleB",
                  A + "domain.model.CycleModelSide",
                  A + "domain.service.CycleServiceSide",
                  A + "domain.event.ViaEvent",
                  A + "domain.repository.ViaRepository")),
          Map.entry("R14", List.of(A + "domain.model.MutableValue", A + "domain.event.ClassEvent")),
          Map.entry("R15", List.of(A + "domain.model.TwoComponentId")),
          Map.entry(
              "R16",
              List.of(
                  A + "contracts.events.UnannotatedEvent is not annotated",
                  A + "contracts.events.NotAnEvent is a top-level type",
                  A
                      + "contracts.events.MisnamedEvent has @IntegrationEventType(name = \"SomethingElse\")",
                  A
                      + "infrastructure.messaging.EventOutsideContracts implements IntegrationEvent outside",
                  "name \"AlphaDup\" is not unique")),
          Map.entry(
              "R17",
              List.of(
                  A + "api.BadController maps \"/alphas\"",
                  A + "api.BadController.list() is a handler method without",
                  A + "infrastructure.adapter.ControllerOutsideApi is a @RestController outside")),
          Map.entry(
              "R18",
              List.of(
                  A
                      + "contracts.events.LeakyEvent carries personal data component LeakyEvent.contact.emailAddress")),
          Map.entry(
              "R19",
              List.of(
                  A
                      + "infrastructure.persistence.WrongSchemaJpaEntity has @Table(schema = \"beta\")",
                  A + "infrastructure.adapter.EntityOutsidePersistence is an @Entity outside")),
          Map.entry(
              "R20",
              List.of(
                  A + "infrastructure.adapter.FieldInjected.adapter is annotated @Autowired",
                  A + "infrastructure.adapter.FieldInjected.x is annotated @Value",
                  A + "infrastructure.adapter.FieldInjected.setAdapter(")),
          Map.entry("R21", List.of(A + "infrastructure.adapter.HandlerInInfrastructure")),
          Map.entry(
              "R25",
              List.of(
                  A + "domain.model.Role redefines kernel type Role",
                  A + "contracts.events.SeekerDataPurged redefines SeekerDataPurged",
                  A + "contracts.schema.SchemaThing is in contracts package")),
          Map.entry(
              "R26",
              List.of(
                  A
                      + "infrastructure.adapter.UsesStaffContract depends on @StaffOnly type "
                      + Fixtures.ROOT
                      + ".broken.beta.contracts.api.BetaStaffCommands outside module backoffice")),
          Map.entry(
              "N01",
              List.of(
                  A + "MisplacedInModuleRoot is not in one of the layers",
                  A + "domain.entities.WrongSubPackage is in sub-package domain.entities",
                  A + "contracts.schema.SchemaThing is in sub-package contracts.schema")),
          Map.entry("N02", List.of(A + "domain.model.EventInModel")),
          Map.entry(
              "N03",
              List.of(
                  A + "application.command.CreateAlphaProcessor",
                  A + "application.subscriber.BetaHappenedListener")),
          Map.entry("N04", List.of(A + "application.command.ClassCommand")),
          Map.entry(
              "N05",
              List.of(
                  A + "infrastructure.persistence.AlphaRecord must be named",
                  A + "infrastructure.persistence.ThingJpaEntity has @Entity(name = \"\")")),
          Map.entry("N06", List.of(A + "api.dto.AlphaPayload", A + "api.dto.ClassResponse")),
          Map.entry(
              "N07",
              List.of(
                  A + "domain.model.MisplacedRepository",
                  A + "domain.repository.ConcreteRepositoryImpl")),
          Map.entry(
              "S34a",
              List.of(A + "contracts.api.ZonedDto", A + "application.query.UsesLegacyDate")),
          Map.entry("S34b", List.of(A + "domain.model.ClockHoldingAggregate.clock holds a Clock")),
          Map.entry(
              "K01",
              List.of(BK + "sharedkernel.KernelUsesApplication", BK + "domain.KernelUsesSpring")),
          Map.entry("K02", List.of(A + "infrastructure.adapter.UsesTestingFixture")));

  static Stream<Arguments> expectations() {
    return EXPECTED.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .flatMap(e -> e.getValue().stream().map(fragment -> arguments(e.getKey(), fragment)));
  }

  private static EvaluationResult evaluate(String ruleId) {
    Scope scope = KERNEL_SCOPED.contains(ruleId) ? Fixtures.brokenKernel() : Fixtures.broken();
    return new JobSiteRules(scope).all().get(ruleId).evaluate(BROKEN);
  }

  @Test
  @DisplayName("every rule of JobSiteRules.all() has at least one broken sample")
  void every_rule_has_a_broken_sample() {
    assertThat(EXPECTED.keySet())
        .containsExactlyInAnyOrderElementsOf(new JobSiteRules(Fixtures.broken()).all().keySet());
  }

  @ParameterizedTest(name = "{0} reports {1}")
  @MethodSource("expectations")
  void rule_reports_the_deliberate_violation(String ruleId, String fragment) {
    EvaluationResult result = evaluate(ruleId);
    assertThat(result.hasViolation()).as(ruleId + " has violations").isTrue();
    List<String> details = result.getFailureReport().getDetails();
    assertThat(details)
        .as(ruleId + " report:%n%s", details.stream().collect(Collectors.joining("\n")))
        .anyMatch(d -> d.contains(fragment));
  }

  /**
   * questions.md §J Q-8: R6 and R11 exempt exactly {@code buildingblocks.testing..}. In the
   * broken-kernel scope the class in {@code brokenkernel.testing} is not reported, while the same
   * class in the look-alike package {@code brokenkernel.testingx} is.
   */
  @ParameterizedTest(name = "{0}: buildingblocks.testing exempt, testingx look-alike reported")
  @ValueSource(strings = {"R06", "R11"})
  void testing_exemption_is_exact(String ruleId) {
    List<String> details =
        new JobSiteRules(Fixtures.brokenKernel())
            .all()
            .get(ruleId)
            .evaluate(BROKEN)
            .getFailureReport()
            .getDetails();
    assertThat(details)
        .as(ruleId + " report:%n%s", String.join("\n", details))
        .anyMatch(d -> d.contains(BK + "testingx.LookAlikeTestConfiguration"))
        .noneMatch(d -> d.contains(BK + "testing.ExemptTestConfiguration"));
  }
}
