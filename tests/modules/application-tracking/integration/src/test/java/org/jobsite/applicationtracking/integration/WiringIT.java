package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.applicationtracking.contracts.api.ApplicationReader;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * What the module configurations register with Spring: the subscriber registry (T-BC13-I10,
 * AC-BC13-12) and the {@code ApplicationReader} facade (slice plan G8, T-BC13-A18 on the real
 * stack).
 */
class WiringIT extends ApplicationTrackingIntegrationTest {

  @Autowired private List<HandlerSet> handlerSets;
  @Autowired private ApplicationReader reader;

  @Test
  @DisplayName(
      "T-BC13-I10 AC-BC13-12 G-XQ-42 the module's HandlerSet bean has event handlers for #8, #9, #26, #28 and #48 under the names of package §8.2 and for nothing else (no #27 handler)")
  void subscriberRegistry() {
    HandlerSet mine =
        handlerSets.stream()
            .filter(h -> h.module().equals(new ModuleId("application-tracking")))
            .findFirst()
            .orElseThrow();

    assertThat(
            mine.eventHandlers().stream()
                .map(IntegrationEventHandler::name)
                .collect(Collectors.toSet()))
        .isEqualTo(
            Set.of(
                "application-tracking.OnAccountDeletionRequested",
                "application-tracking.OnJobSeekerDeactivated",
                "application-tracking.OnJobExpired",
                "application-tracking.OnJobSuspended",
                "application-tracking.OnJobSeekerReactivated"));
    assertThat(mine.eventHandlers()).hasSize(5);
  }

  @Test
  @DisplayName(
      "T-BC13-A18 the ApplicationReader facade answers the summary of an application (ids, status, times; no personal data) and an empty Optional for an unknown id, through the query bus of the real context")
  void applicationReaderFacade() {
    EmployerId employer = newEmployer();
    JobPostingId job = givenJob(employer);
    JobSeekerId seeker = newSeeker();
    givenProfile(seeker);
    ApplicationId id = apply(seeker, job);

    ApplicationSummaryView view = reader.findById(id.value()).orElseThrow();

    assertThat(view.applicationId()).isEqualTo(id.value());
    assertThat(view.jobSeekerId()).isEqualTo(seeker);
    assertThat(view.jobPostingId()).isEqualTo(job);
    assertThat(view.employerId()).isEqualTo(employer);
    assertThat(view.status()).isEqualTo("SUBMITTED");
    assertThat(view.lastStatusChangeAt()).isEqualTo(view.submittedAt());
    assertThat(reader.findById(UUID.randomUUID())).isEmpty();
  }
}
