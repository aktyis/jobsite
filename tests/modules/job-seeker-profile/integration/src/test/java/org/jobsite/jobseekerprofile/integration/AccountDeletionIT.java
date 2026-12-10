package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.UploadResumeCommand;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.integration.support.AccountDeletionItSupport;
import org.jobsite.jobseekerprofile.integration.support.ItSections;
import org.jobsite.jobseekerprofile.integration.support.StubDocumentStore;
import org.jobsite.jobseekerprofile.integration.support.StubTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — SAGA-AD-1/AD-2 on PostgreSQL through the kernel relay and inbox: own #8 starts the
 * process, #46 acks are deduped by the inbox (eventId) and by the ack PK (context), the 7th ack
 * commits {@code COMPLETED} with the #53 outbox row or nothing, and own #53 marks the seeker
 * DELETED in its own transaction (T-BC04-I05, I06, I07, I10, I12; T-SAGA-AccountDeletion-03).
 */
class AccountDeletionIT extends AccountDeletionItSupport {

  private static final String RESUME_PARSED_HANDLER = "job-seeker-profile.ResumeParsedHandler";

  private static Instant instant(Object value) {
    return ((Timestamp) value).toInstant();
  }

  @Test
  @DisplayName(
      "T-BC04-I05 AC-BC04-52 the same #46 eventId delivered twice: one account_deletion_ack row and one inbox row")
  void sameEventTwice() {
    JobSeekerId id = givenDeletionStarted(givenActiveSeeker());
    EventEnvelope<SeekerDataPurged> envelope = purged(id, PurgeContext.CVA);

    deliver(source(PurgeContext.CVA), envelope);
    deliver(source(PurgeContext.CVA), envelope);

    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(envelope.eventId(), ACK_HANDLER)));
    assertThat(ackRows(id)).isOne();
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.inbox WHERE event_id = ?",
                envelope.eventId()))
        .isOne();
    Map<String, Object> row =
        jdbc.sql(
                "SELECT context, source_event_id FROM job_seeker_profile.account_deletion_ack"
                    + " WHERE job_seeker_id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    assertThat(row.get("context")).isEqualTo("CVA");
    assertThat(row.get("source_event_id")).isEqualTo(envelope.eventId());
    assertThat(processState(id)).isEqualTo("IN_PROGRESS");
  }

  @Test
  @DisplayName(
      "T-BC04-I06 AC-BC04-47 two different eventIds for the same (jobSeekerId, CVA): both inbox rows PROCESSED, still one ack row (PK)")
  void sameContextTwice() {
    JobSeekerId id = givenDeletionStarted(givenActiveSeeker());

    EventEnvelope<SeekerDataPurged> first = ack(id, PurgeContext.CVA);
    EventEnvelope<SeekerDataPurged> second = ack(id, PurgeContext.CVA);

    await(Duration.ofSeconds(20))
        .until(() ->
            "PROCESSED".equals(inboxStatus(first.eventId(), ACK_HANDLER))
                && "PROCESSED".equals(inboxStatus(second.eventId(), ACK_HANDLER)));
    assertThat(ackRows(id)).isOne();
  }

  @Test
  @DisplayName(
      "T-BC04-I10 T-BC04-I12 T-SAGA-AccountDeletion-03 AC-BC04-45 6 acks, then the 7th ack with a forced outbox failure: inbox FAILED, still IN_PROGRESS, no 7th ack row and no #53; once the fault is gone the retried ack commits COMPLETED, completed_at and exactly one #53 (requestedAt, completedAt) together")
  void seventhAckAtomic() throws Exception {
    JobSeekerId id = givenDeletionStarted(givenActiveSeeker());
    givenAcks(id, EnumSet.complementOf(EnumSet.of(PurgeContext.IAM)));
    Instant requestedAt =
        instant(
            jdbc.sql(
                    "SELECT requested_at FROM job_seeker_profile.account_deletion"
                        + " WHERE job_seeker_id = :id")
                .param("id", id.value())
                .query()
                .singleRow()
                .get("requested_at"));

    EventEnvelope<SeekerDataPurged> seventh;
    try (AutoCloseable trigger = failingOutbox("i12_fail")) {
      seventh = ack(id, PurgeContext.IAM);
      await(Duration.ofSeconds(20))
          .until(() -> "FAILED".equals(inboxStatus(seventh.eventId(), ACK_HANDLER)));

      assertThat(processState(id)).isEqualTo("IN_PROGRESS");
      assertThat(ackRows(id)).isEqualTo(6);
      assertThat(outbox(id, "AccountDeletionCompleted")).isEmpty();
    }
    clock.advance(Duration.ofSeconds(5));

    await(Duration.ofSeconds(30)).until(() -> "COMPLETED".equals(processState(id)));
    Map<String, Object> process =
        jdbc.sql(
                "SELECT completed_at, escalated_at FROM job_seeker_profile.account_deletion"
                    + " WHERE job_seeker_id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    assertThat(process.get("completed_at")).isNotNull();
    assertThat(process.get("escalated_at")).isNull();
    assertThat(ackRows(id)).isEqualTo(7);
    List<Map<String, Object>> completed = outbox(id, "AccountDeletionCompleted");
    assertThat(completed).hasSize(1);
    String payload = (String) completed.get(0).get("payload");
    assertThat(payload).contains(requestedAt.toString().replace("Z", ""));
    assertThat(payload).contains("completedAt");
    assertThat(completed.get(0).get("aggregate_type")).isEqualTo("JobSeeker");
    assertThat(inboxStatus(seventh.eventId(), ACK_HANDLER)).isEqualTo("PROCESSED");
  }

  @Test
  @DisplayName(
      "T-BC04-I07 T-SAGA-AccountDeletion-04 AC-BC04-53 own #53 relayed to OnAccountDeletionCompletedMarkDeleted: email/mobile/name NULL, profile_suggestion and parse_decision rows gone, still exactly one #53; a new registration with the same email and mobile succeeds")
  void markDeletedPersisted() {
    String email = newEmail();
    String mobile = newMobile();
    JobSeekerId id = givenActiveSeeker(email, mobile);
    givenSection(id, ProfileSection.SKILLS, ItSections.skills(StubTaxonomyReader.JAVA));
    byte[] content = "%PDF-1.4 cv".getBytes(StandardCharsets.US_ASCII);
    ResumeId resume =
        assertSuccess(
            commandBus.send(
                new UploadResumeCommand(
                    id,
                    "cv.pdf",
                    StubDocumentStore.PDF,
                    content.length,
                    new ByteArrayInputStream(content))));
    UUID parsed = UUID.randomUUID();
    UUID f1 = UUID.randomUUID();
    UUID f2 = UUID.randomUUID();
    parsedResumeReader.givenFields(
        parsed,
        List.of(
            new ExtractedFieldView(f1, "SKILL", "sql", StubTaxonomyReader.SQL, 90, false),
            new ExtractedFieldView(f2, "SKILL", "jav", "SK-JAV", 40, true)));
    var parsedEnvelope =
        deliver(
            new ModuleId("cv-job-analysis"),
            new ResumeParsed(
                id, resume.value(), parsed, Language.EN, new TaxonomyVersion(1), 2, 1));
    await(Duration.ofSeconds(20))
        .until(
            () -> "PROCESSED".equals(inboxStatus(parsedEnvelope.eventId(), RESUME_PARSED_HANDLER)));
    assertSuccess(
        commandBus.send(new ApplyParseSuggestionsCommand(id, List.of(f1), List.of(), List.of())));
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.profile_suggestion WHERE job_seeker_id = ?",
                id.value()))
        .isOne();
    givenDeletionStarted(id);

    givenAcks(id, EnumSet.allOf(PurgeContext.class));

    await(Duration.ofSeconds(30)).until(() -> "DELETED".equals(accountStatus(id)));
    Map<String, Object> row =
        jdbc.sql(
                "SELECT first_name, last_name, email, mobile, gender, public_link_token, deleted_at"
                    + " FROM job_seeker_profile.job_seeker WHERE id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    assertThat(row.get("first_name")).isNull();
    assertThat(row.get("last_name")).isNull();
    assertThat(row.get("email")).isNull();
    assertThat(row.get("mobile")).isNull();
    assertThat(row.get("gender")).isNull();
    assertThat(row.get("public_link_token")).isNull();
    assertThat(row.get("deleted_at")).isNotNull();
    for (String table :
        List.of("profile_suggestion", "parse_decision", "skill_entry", "supplementary_document")) {
      assertThat(
              count(
                  "SELECT count(*) FROM job_seeker_profile." + table + " WHERE job_seeker_id = ?",
                  id.value()))
          .as(table)
          .isZero();
    }
    assertThat(outbox(id, "AccountDeletionCompleted")).hasSize(1);
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.account_deletion_ack WHERE job_seeker_id = ?",
                id.value()))
        .as("the process evidence is kept after DELETED")
        .isEqualTo(7);

    assertSuccess(register(email, mobile));
  }
}
