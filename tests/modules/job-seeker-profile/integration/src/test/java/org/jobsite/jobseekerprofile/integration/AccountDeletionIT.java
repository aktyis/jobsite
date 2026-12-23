package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.RequestAccountDeletionCommand;
import org.jobsite.jobseekerprofile.application.command.SetJobPreferencesCommand;
import org.jobsite.jobseekerprofile.application.command.UploadResumeCommand;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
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
      "T-BC04-I10 T-BC04-I12 T-SAGA-AccountDeletion-03 AC-BC04-45 6 acks, then the 7th ack with a forced outbox failure: inbox FAILED, still IN_PROGRESS, no 7th ack row and no #53; once the fault is gone the retried ack commits COMPLETED, completed_at and exactly one #53 whose payload requestedAt/completedAt equal the DB columns and whose causation/correlation are the 7th ack's")
  void seventhAckAtomic() throws Exception {
    JobSeekerId id = givenDeletionStarted(givenActiveSeeker());
    givenAcks(id, EnumSet.complementOf(EnumSet.of(PurgeContext.IAM)));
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
    Map<String, Object> row53 = completed.get(0);
    Map<String, Object> times =
        jdbc.sql(
                "SELECT requested_at, completed_at FROM job_seeker_profile.account_deletion"
                    + " WHERE job_seeker_id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    JsonNode payload = objectMapper.readTree((String) row53.get("payload"));
    assertThat(payload.path("jobSeekerId").asText()).isEqualTo(id.value().toString());
    assertThat(Instant.parse(payload.path("requestedAt").asText()))
        .isEqualTo(instant(times.get("requested_at")));
    assertThat(Instant.parse(payload.path("completedAt").asText()))
        .isEqualTo(instant(times.get("completed_at")));
    assertThat(row53.get("aggregate_type")).isEqualTo("JobSeeker");
    assertThat(row53.get("causation_id"))
        .as("#53 is caused by the 7th ack")
        .isEqualTo(seventh.eventId());
    assertThat(row53.get("correlation_id")).isEqualTo(seventh.correlationId());
    assertThat(inboxStatus(seventh.eventId(), ACK_HANDLER)).isEqualTo("PROCESSED");
  }

  @Test
  @DisplayName(
      "T-BC04-I07 T-SAGA-AccountDeletion-04 AC-BC04-53 INV-BC04-15 own #53 relayed to OnAccountDeletionCompletedMarkDeleted for a seeker with every section, preferences, consent, link, a supplementary document, a resume, suggestions, decisions and a deactivation: every personal column NULL or default, every child table empty (resume and supplementary_document included), the process evidence kept, exactly one #53; the same email and mobile register again")
  void markDeletedPersisted() {
    String email = newEmail();
    String mobile = newMobile();
    JobSeekerId id = givenActiveSeeker(email, mobile);
    givenSection(id, ProfileSection.EDUCATION, ItSections.education("Birzeit University"));
    givenSection(
        id, ProfileSection.EXPERIENCE, ItSections.experience("Acme", StubTaxonomyReader.DEVELOPER));
    givenSection(id, ProfileSection.SKILLS, ItSections.skills(StubTaxonomyReader.JAVA));
    givenSection(
        id, ProfileSection.TRAINING, ItSections.training(StubTaxonomyReader.FORKLIFT, "Forklift"));
    givenSection(id, ProfileSection.RECENT_SALARY, ItSections.salary("4500"));
    givenSection(id, ProfileSection.ADDRESSES, ItSections.addresses("RAMALLAH"));
    givenSection(
        id,
        ProfileSection.SOCIAL_AND_BIO,
        ItSections.socialAndBio("https://www.linkedin.com/in/lina"));
    assertSuccess(
        commandBus.send(
            new SetJobPreferencesCommand(
                id,
                new JobPreference(
                    Set.of(ContractType.FULL_TIME),
                    Set.of("IT"),
                    Set.of(new Location("RAMALLAH", null)),
                    new SalaryRange(
                        new BigDecimal("3000"),
                        new BigDecimal("6000"),
                        Currency.getInstance("ILS")),
                    Set.of(WorkArrangement.HYBRID)))));
    assertSuccess(commandBus.send(new ChangeBehaviorConsentCommand(id, true)));
    assertSuccess(
        commandBus.send(new EnablePublicProfileLinkCommand(id, Set.of(PublicField.NAME))));
    byte[] cert = "%PDF-1.4 cert".getBytes(StandardCharsets.US_ASCII);
    assertSuccess(
        commandBus.send(
            new AddSupplementaryDocumentCommand(
                id,
                "Forklift certificate",
                StubDocumentStore.PDF,
                cert.length,
                new ByteArrayInputStream(cert))));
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
    assertSuccess(
        commandBus.send(new DeactivateJobSeekerCommand(id, "moving abroad", false, true)));
    for (String table : CHILD_TABLES) {
      assertThat(childRows(table, id)).as("seeded %s", table).isPositive();
    }
    givenDeletionStarted(id);

    givenAcks(id, EnumSet.allOf(PurgeContext.class));

    await(Duration.ofSeconds(30)).until(() -> "DELETED".equals(accountStatus(id)));
    Map<String, Object> row =
        jdbc.sql(
                "SELECT first_name, last_name, email, mobile, gender, recent_salary_amount,"
                    + " recent_salary_currency, current_governorate, current_locality,"
                    + " current_line, permanent_governorate, permanent_locality, permanent_line,"
                    + " bio, bio_language, personal_statement, personal_statement_language,"
                    + " preferences::text AS preferences, public_fields::text AS public_fields,"
                    + " public_link_token, public_link_created_at, deactivation_reason,"
                    + " deactivated_by_admin, deactivated_at, behavior_consent_given, deleted_at"
                    + " FROM job_seeker_profile.job_seeker WHERE id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    for (String column :
        List.of(
            "first_name",
            "last_name",
            "email",
            "mobile",
            "gender",
            "recent_salary_amount",
            "recent_salary_currency",
            "current_governorate",
            "current_locality",
            "current_line",
            "permanent_governorate",
            "permanent_locality",
            "permanent_line",
            "bio",
            "bio_language",
            "personal_statement",
            "personal_statement_language",
            "public_link_token",
            "public_link_created_at",
            "deactivation_reason",
            "deactivated_by_admin",
            "deactivated_at")) {
      assertThat(row.get(column)).as(column).isNull();
    }
    assertThat(row.get("preferences")).isEqualTo("{}");
    assertThat(row.get("public_fields")).isEqualTo("[]");
    assertThat(row.get("behavior_consent_given")).isEqualTo(false);
    assertThat(row.get("deleted_at")).isNotNull();
    for (String table : CHILD_TABLES) {
      assertThat(childRows(table, id)).as(table).isZero();
    }
    assertThat(outbox(id, "AccountDeletionCompleted")).hasSize(1);
    assertThat(ackRows(id)).as("the process evidence is kept after DELETED").isEqualTo(7);
    assertThat(processState(id)).isEqualTo("COMPLETED");

    assertSuccess(register(email, mobile));
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-06 AC-BC04-52 Saga F-1 on the real inbox: #46 before any process row → inbox FAILED (never REJECTED); after RequestAccountDeletion and the start handler, the retried ack is PROCESSED and recorded")
  void lateAckRetried() {
    JobSeekerId id = givenActiveSeeker();
    EventEnvelope<SeekerDataPurged> early = ack(id, PurgeContext.MR);
    await(Duration.ofSeconds(20))
        .until(() ->
            inboxStatus(early.eventId(), ACK_HANDLER) != null
                && !"RECEIVED".equals(inboxStatus(early.eventId(), ACK_HANDLER)));
    assertThat(inboxStatus(early.eventId(), ACK_HANDLER)).isEqualTo("FAILED");

    givenDeletionStarted(id);
    clock.advance(Duration.ofSeconds(5));

    await(Duration.ofSeconds(30))
        .until(() -> "PROCESSED".equals(inboxStatus(early.eventId(), ACK_HANDLER)));
    assertThat(ackRows(id)).isOne();
    assertThat(processState(id)).isEqualTo("IN_PROGRESS");
  }

  @Test
  @DisplayName(
      "AC-BC04-35 K-41 RequestAccountDeletion with a forced outbox failure: the seeker stays ACTIVE, no #8 row, no process; afterwards the same request succeeds")
  void requestRollsBack() throws Exception {
    JobSeekerId id = givenActiveSeeker();

    try (AutoCloseable trigger = failingOutbox("n5_fail")) {
      Result<?> outcome;
      try {
        outcome = commandBus.send(new RequestAccountDeletionCommand(id, true));
      } catch (RuntimeException expected) {
        outcome = null;
      }
      assertThat(outcome == null || outcome.isFailure())
          .as("must not succeed while the outbox insert fails: %s", outcome)
          .isTrue();
    }

    assertThat(accountStatus(id)).isEqualTo("ACTIVE");
    assertThat(outbox(id, "AccountDeletionRequested")).isEmpty();
    assertThat(processState(id)).isNull();
    givenDeletionStarted(id);
    assertThat(accountStatus(id)).isEqualTo("DELETION_REQUESTED");
  }

  private static final List<String> CHILD_TABLES =
      List.of(
          "education_entry",
          "experience_entry",
          "skill_entry",
          "training_entry",
          "social_link",
          "resume",
          "profile_suggestion",
          "parse_decision",
          "supplementary_document");

  private long childRows(String table, JobSeekerId id) {
    return count(
        "SELECT count(*) FROM job_seeker_profile." + table + " WHERE job_seeker_id = ?",
        id.value());
  }
}
