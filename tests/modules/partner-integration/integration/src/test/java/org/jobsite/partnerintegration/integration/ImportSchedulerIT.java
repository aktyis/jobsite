package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.partnerintegration.integration.support.PartnerIntegrationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Package §7 ({@code ImportRunWorker} "scheduled, every 10 s") and plan rule 10 ({@code
 * jobsite.partner.import.worker-delay}): the module schedules the worker itself. Observable check,
 * independent of the mechanism ({@code @Scheduled} or a lifecycle executor): with a 1-second delay,
 * a queued run completes without any test calling {@code processNext()}. Own context, closed after
 * the class so its fast scheduler never runs during the other ITs (review S-3).
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ImportSchedulerIT extends PartnerIntegrationIntegrationTest {

  @DynamicPropertySource
  static void fastWorker(DynamicPropertyRegistry registry) {
    registry.add("jobsite.partner.import.worker-delay", () -> "PT1S");
  }

  @Test
  @DisplayName(
      "Package §7 plan rule 10 the ImportRunWorker is scheduled by the module with jobsite.partner.import.worker-delay: a queued run reaches COMPLETED with no direct processNext() call")
  void workerRunsOnItsOwnSchedule() throws Exception {
    Partner p = importReady();
    String ref = "IT-" + tag();

    UUID run = queue(p, csv(row(ref, "Accountant")));

    await()
        .atMost(Duration.ofSeconds(30))
        .pollInterval(Duration.ofMillis(200))
        .untilAsserted(() -> assertThat(runColumn(run, "status")).isEqualTo("COMPLETED"));
    assertThat(runColumn(run, "accepted")).isEqualTo(1);
    assertThat(importedPayload(p.id(), ref)).isNotNull();
  }
}
