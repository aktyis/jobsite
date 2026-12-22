package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.CONTACT_EMAIL;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.CONTACT_NAME;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.CONTACT_PHONE;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.csv;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.link;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.row;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.partnerintegration.acceptance.support.LogCapture;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * NFR-39, INV-BC08-10, slice plan rule 8 and §Q P3-OUTBOX-PII: the technical contact never appears
 * in an event or a log line; logs carry IDs, codes and counts only, never the uploaded file name or
 * raw CSV values (P3-BC08-P02 allows the advert text in #35 only).
 */
@Tag("BC-08")
class NoPersonalDataAcceptanceTest {

  private static final String SECRET_TITLE = "Clerk-call-Mr-Haddad";
  private static final String SECRET_NOTE = "PARTNER-ONLY-NOTE";

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  @Test
  @DisplayName(
      "NFR-39 INV-BC08-10 a full partner lifecycle (register, duplicate registration, approve, suspend, reinstate, mapping errors, imports with accepted, rejected and failed rows, a reclaim) logs no contact name, email or phone, no file name and no raw CSV value; no event carries the contact data")
  void noPersonalData() {
    List<String> logLines;
    Partner p;
    try (LogCapture logs = new LogCapture()) {
      p = h.givenRegistered(PartnerIntegrationHarness.WEBSITE);
      h.register(PartnerIntegrationHarness.registration(p.user(), "https://second.ps"));
      h.approve(p);
      h.admin.suspend(p.id(), ADMIN, "abuse");
      h.admin.reinstate(p.id(), ADMIN);
      int v = h.saveDraft(p, p.actor(), PartnerIntegrationHarness.standardMappings()).value();
      h.activate(p, p.actor(), v);
      h.compliance.rejectIdentifier(
          "R-3", new ComplianceIssue("title", "TOO_SHORT", "title too short"));
      h.compliance.failIdentifier("R-4");
      h.importAndProcess(
          p,
          csv(
              row("R-1", SECRET_TITLE),
              row("R-2", SECRET_TITLE, "2026-31-12", "Full time", link("R-2")),
              row("R-3", SECRET_TITLE),
              row("R-4", SECRET_TITLE),
              row("R-5", SECRET_TITLE, "31/12/2026", "Full time", "")));
      var stuck = h.givenQueued(p, p.actor(), csv(row("R-6", SECRET_TITLE)), false);
      h.runs.simulateCrashedClaim(stuck.importRunId(), h.clock.instant());
      h.clock.advance(Duration.ofMinutes(31));
      h.worker.processNext();
      logLines = logs.texts();
    }

    for (String line : logLines) {
      assertThat(line)
          .as("log line leaks data")
          .doesNotContain(CONTACT_NAME)
          .doesNotContain(CONTACT_EMAIL)
          .doesNotContain(CONTACT_PHONE)
          .doesNotContain("jobs.csv")
          .doesNotContain(SECRET_TITLE)
          .doesNotContain(SECRET_NOTE)
          .doesNotContain("2026-31-12");
    }
    assertThat(h.importedRefs(p.id()))
        .as("the lifecycle really imported")
        .containsExactly("R-1", "R-6");
    for (IntegrationEvent e : h.events.events()) {
      assertThat(e.toString())
          .doesNotContain(CONTACT_NAME)
          .doesNotContain(CONTACT_EMAIL)
          .doesNotContain(CONTACT_PHONE)
          .doesNotContain(SECRET_NOTE);
    }
  }
}
