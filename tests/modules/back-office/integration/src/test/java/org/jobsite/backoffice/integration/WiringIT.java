package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.backoffice.contracts.api.SystemSettingReader;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** What the module configurations register with Spring: the subscriber registry (T-BC14-I14). */
class WiringIT extends BackOfficeIntegrationTest {

  @Autowired private List<HandlerSet> handlerSets;
  @Autowired private SystemSettingReader reader;

  private HandlerSet mine() {
    return handlerSets.stream()
        .filter(h -> h.module().equals(new ModuleId("back-office")))
        .findFirst()
        .orElseThrow();
  }

  @Test
  @DisplayName(
      "T-BC14-I14 plan rule 4 the module's HandlerSet bean has event handlers for #21b, #21a, #18 and #34 under the names of package 8.2 and for nothing else")
  void subscriberRegistry() {
    assertThat(
            mine().eventHandlers().stream()
                .map(IntegrationEventHandler::name)
                .collect(Collectors.toSet()))
        .isEqualTo(
            Set.of(
                "back-office.OnEmployerVerificationFailed",
                "back-office.OnEmployerVerified",
                "back-office.OnMatchingWeightsChanged",
                "back-office.OnPartnerOnboarded"));
    assertThat(mine().eventHandlers()).hasSize(4);
  }

  @Test
  @DisplayName(
      "T-BC14-I14 AC-BC14-03 the registry holds no handler for #49 EmployerVerificationRejected, #50 EmployerVerificationRevoked or #51 EmployerReactivated (not consumed, EM 3), and none for #8 AccountDeletionRequested or any seeker-purge event (BC-14 is no purger)")
  void noHandlerForTheEventsBackOfficeDoesNotConsume() {
    Set<String> eventTypes =
        mine().eventHandlers().stream()
            .map(h -> h.eventType().getSimpleName())
            .collect(Collectors.toSet());

    assertThat(eventTypes)
        .containsExactlyInAnyOrder(
            "EmployerVerificationFailed",
            "EmployerVerified",
            "MatchingWeightsChanged",
            "PartnerOnboarded");
    assertThat(eventTypes)
        .doesNotContain(
            "EmployerVerificationRejected",
            "EmployerVerificationRevoked",
            "EmployerReactivated",
            "AccountDeletionRequested",
            "SeekerDataPurged");
  }

  @Test
  @DisplayName(
      "package 9.1 the SystemSettingReader facade is a bean of the context and answers from the schema the module's own migration created")
  void readerFacadeIsWired() {
    assertThat(reader.findByPrefix("identity-access.")).hasSize(17);
  }
}
