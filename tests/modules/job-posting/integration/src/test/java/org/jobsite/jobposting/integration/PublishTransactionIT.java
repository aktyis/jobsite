package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.jobposting.application.command.EditJobPostingCommand;
import org.jobsite.jobposting.application.command.PublishJobPostingCommand;
import org.jobsite.jobposting.application.query.GetJobPostingQuery;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S2 (+ S7 #28) — publish and outbox in one transaction; outbox payloads (I03, I12). */
class PublishTransactionIT extends JobPostingIntegrationTest {

  private static final String NOTE = "Moderator note naming Rana Haddad 0599123456";

  private static List<String> fieldNames(JsonNode node) {
    List<String> names = new ArrayList<>();
    node.fieldNames().forEachRemaining(names::add);
    return names;
  }

  @Test
  @DisplayName(
      "T-BC07-I03 AC-BC07-03 publish commits job_posting.status = ACTIVE, the history row and one outbox JobPublished together; a forced outbox failure leaves neither (still DRAFT, no outbox row, no new history row)")
  void publishIsAtomic() {
    Emp e = newEmployer();
    JobPostingId id = createDraft(e, form());
    Runnable drop = failOutboxInsert("JobPublished", id.value().toString());
    try {
      try {
        Result<Void> r = commands.send(new PublishJobPostingCommand(e.actor(), id));
        assertThat(r.isSuccess())
            .as("publish must not succeed while the outbox insert fails")
            .isFalse();
      } catch (RuntimeException expected) {
        // the forced database error may surface as an exception from the bus
      }
      assertThat(status(id)).isEqualTo("DRAFT");
      assertThat(postingColumn(id, "published_at")).isNull();
      assertThat(outboxCount("JobPublished", id)).isZero();
      assertThat(
              count(
                  "SELECT count(*) FROM job_posting.job_posting_status_history WHERE job_posting_id = ?",
                  id.value()))
          .isOne();
    } finally {
      drop.run();
    }

    assertSuccess(commands.send(new PublishJobPostingCommand(e.actor(), id)));

    assertThat(status(id)).isEqualTo("ACTIVE");
    assertThat(postingColumn(id, "published_at")).isNotNull();
    assertThat(outboxCount("JobPublished", id)).isOne();
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.job_posting_status_history WHERE job_posting_id = ?",
                id.value()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC07-I12 Foundations §3.8 outbox payload of JobPublished: jobPostingId and employerId as plain UUID strings, postingSource EMPLOYER, publishedAt, deadline (ISO date); aggregate_type JobPosting; JobUpdated carries changedFields only")
  void jobPublishedPayload() throws Exception {
    Emp e = newEmployer();
    JobPostingId id = createActive(e);

    JsonNode p = outboxPayload("JobPublished", id);
    assertThat(fieldNames(p))
        .containsExactlyInAnyOrder(
            "jobPostingId", "employerId", "postingSource", "publishedAt", "deadline");
    assertThat(p.path("jobPostingId").isTextual()).isTrue();
    assertThat(p.path("jobPostingId").asText()).isEqualTo(id.value().toString());
    assertThat(p.path("employerId").asText()).isEqualTo(e.employerId().value().toString());
    assertThat(p.path("postingSource").asText()).isEqualTo("EMPLOYER");
    assertThat(p.path("deadline").asText()).isEqualTo(form().deadline.toString());
    assertThat(p.path("publishedAt").asText()).isNotBlank();
    assertThat(
            jdbc.sql(
                    "SELECT aggregate_type FROM job_posting.outbox WHERE event_type = 'JobPublished'"
                        + " AND aggregate_id = :a")
                .param("a", id.value().toString())
                .query(String.class)
                .single())
        .isEqualTo("JobPosting");
    assertThat(p.toString()).doesNotContain(form().title).doesNotContain(form().summary);

    long version = assertSuccess(queries.ask(new GetJobPostingQuery(e.actor(), id))).version();
    assertSuccess(
        commands.send(
            new EditJobPostingCommand(
                e.actor(), id, form().title("Changed title").details(), version)));
    JsonNode updated = outboxPayload("JobUpdated", id);
    assertThat(fieldNames(updated)).containsExactlyInAnyOrder("jobPostingId", "changedFields");
    assertThat(updated.path("changedFields").get(0).asText()).isEqualTo("title");
    assertThat(updated.toString()).doesNotContain("Changed title");
  }

  @Test
  @DisplayName(
      "T-BC07-I12 P3-BC07-C28 P3-OUTBOX-PII outbox payload of JobSuspended has exactly jobPostingId, reasonCode (enum name), moderatorId (UUID string); the moderator note is stored only in job_posting_status_history.moderator_note")
  void jobSuspendedPayload() throws Exception {
    Emp e = newEmployer();
    JobPostingId id = createActive(e);
    AdminId admin = new AdminId(UUID.randomUUID());

    assertSuccess(moderation.suspend(id, admin, JobSuspensionReason.LABOR_LAW_VIOLATION, NOTE));

    JsonNode p = outboxPayload("JobSuspended", id);
    assertThat(fieldNames(p))
        .containsExactlyInAnyOrder("jobPostingId", "reasonCode", "moderatorId");
    assertThat(p.path("reasonCode").asText()).isEqualTo("LABOR_LAW_VIOLATION");
    assertThat(p.path("moderatorId").asText()).isEqualTo(admin.value().toString());
    assertThat(p.toString()).doesNotContain("Rana").doesNotContain("0599123456");
    String reason =
        jdbc.sql(
                "SELECT reason FROM job_posting.job_posting_status_history WHERE job_posting_id = :id"
                    + " AND to_status = 'SUSPENDED'")
            .param("id", id.value())
            .query()
            .optionalValue()
            .map(Object::toString)
            .orElse(null);
    Object note =
        jdbc.sql(
                "SELECT moderator_note FROM job_posting.job_posting_status_history"
                    + " WHERE job_posting_id = :id AND to_status = 'SUSPENDED'")
            .param("id", id.value())
            .query()
            .optionalValue()
            .orElse(null);
    assertThat(reason).isEqualTo("LABOR_LAW_VIOLATION");
    assertThat(note).isEqualTo(NOTE);
  }

  @Test
  @DisplayName(
      "T-BC07-I12 AC-BC07-20 JobPublished of a partner posting: employerId null, postingSource PARTNER")
  void partnerJobPublishedPayload() throws Exception {
    PartnerId partner = new PartnerId(UUID.randomUUID());
    deliver(PARTNER_INTEGRATION, imported(partner, "I12-1", canonical("I12-1")));
    await(Duration.ofSeconds(20)).until(() -> partnerPostingId(partner, "I12-1") != null);
    JobPostingId id = new JobPostingId(partnerPostingId(partner, "I12-1"));
    await(Duration.ofSeconds(20)).until(() -> outboxCount("JobPublished", id) == 1);

    JsonNode p = outboxPayload("JobPublished", id);
    assertThat(p.path("employerId").isNull() || p.path("employerId").isMissingNode()).isTrue();
    assertThat(p.path("postingSource").asText()).isEqualTo("PARTNER");
    assertThat(p.toString()).doesNotContain(SOURCE_NAME).doesNotContain("Partner Trading Co");
  }
}
