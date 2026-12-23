package org.jobsite.cvjobanalysis.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.cvjobanalysis.application.process.ReNormalizationWorker;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base of the BC-09 integration tests (Foundations §10.5): one shared context ({@link
 * CvJobAnalysisTestApplication}, profile {@code it}), Flyway schema {@code cv_job_analysis} on the
 * singleton PostgreSQL container. The re-normalization scheduler is off, so tests drive {@link
 * ReNormalizationWorker#processNext()} themselves; the kernel inbox and outbox pollers run every 50
 * ms. Tests isolate themselves with fresh seeker, posting and resume IDs.
 */
@SpringBootTest(
    classes = CvJobAnalysisTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.cv-job-analysis.low-confidence-threshold-default=70",
      "jobsite.cv-job-analysis.renormalization.enabled=false",
      "jobsite.cv-job-analysis.renormalization.batch=50",
      "jobsite.cv-job-analysis.renormalization.delay=PT24H",
      "jobsite.cv-job-analysis.query.translator-timeout=PT0.2S",
      "jobsite.cv-job-analysis.query.budget=PT0.5S"
    })
@ActiveProfiles("it")
@Tag("BC-09")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class CvJobAnalysisIntegrationTest {

  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId JOB_POSTING = new ModuleId("job-posting");
  public static final ModuleId TAXONOMY = new ModuleId("taxonomy");
  public static final ModuleId BACK_OFFICE = new ModuleId("back-office");

  public static final String ON_RESUME_UPLOADED = "cv-job-analysis.OnResumeUploaded";
  public static final String ON_PROFILE_UPDATED = "cv-job-analysis.OnProfileUpdated";
  public static final String ON_CORRECTED_FEEDBACK =
      "cv-job-analysis.OnParsedInformationCorrectedRecordFeedback";
  public static final String ON_ACCOUNT_DELETION = "cv-job-analysis.OnAccountDeletionRequested";
  public static final String ON_JOB_PUBLISHED = "cv-job-analysis.OnJobPublished";
  public static final String ON_TAXONOMY_UPDATED = "cv-job-analysis.OnTaxonomyUpdated";
  public static final String ON_SETTING_CHANGED = "cv-job-analysis.OnSystemSettingChanged";

  public static final String THRESHOLD_KEY = "cv-job-analysis.low-confidence-threshold";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  /** An uploaded CV: ids and the envelope delivered. */
  public record Upload(
      JobSeekerId seeker,
      UUID resumeId,
      DocumentId document,
      EventEnvelope<ResumeUploaded> envelope) {}

  @Autowired protected JdbcClient jdbc;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected FakeUpstreamTextExtractor extractor;
  @Autowired protected FakeUpstreamTranslator translator;
  @Autowired protected FakeUpstreamSeekerProfileReader seekerProfiles;
  @Autowired protected FakeUpstreamJobPostingReader jobPostings;
  @Autowired protected FakeUpstreamTaxonomyReader taxonomy;
  @Autowired protected QueryUnderstanding queryUnderstanding;
  @Autowired protected MatchingProfileReader matchingProfiles;
  @Autowired protected ParsedResumeReader parsedResumeReader;
  @Autowired protected ReNormalizationWorker worker;
  @Autowired protected ParsedResumeRepository parsedResumeRepository;
  @Autowired protected SeekerAnalysisRepository seekerAnalysisRepository;
  @Autowired protected JobAnalysisRepository jobAnalysisRepository;

  protected final EnvelopeFactory envelopes = new EnvelopeFactory();

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  // ------------------------------------------------------------------ ids

  protected static JobSeekerId newSeeker() {
    return new JobSeekerId(UUID.randomUUID());
  }

  // ------------------------------------------------------------------ transport

  /** Hands an envelope to the kernel transport as if relayed from {@code source}'s outbox. */
  protected void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  protected Map<String, Object> inboxRow(EventEnvelope<?> envelope, String handler) {
    return jdbc
        .sql(
            "SELECT status, attempts, last_error FROM cv_job_analysis.inbox"
                + " WHERE event_id = :e AND handler_name = :h")
        .param("e", envelope.eventId())
        .param("h", handler)
        .query()
        .listOfRows()
        .stream()
        .findFirst()
        .orElse(null);
  }

  protected String inboxStatus(EventEnvelope<?> envelope, String handler) {
    Map<String, Object> row = inboxRow(envelope, handler);
    return row == null ? null : (String) row.get("status");
  }

  protected void awaitInbox(EventEnvelope<?> envelope, String handler, String status) {
    await(Duration.ofSeconds(10))
        .untilAsserted(
            () -> assertThat(inboxStatus(envelope, handler)).as(handler).isEqualTo(status));
  }

  protected void awaitAttempted(EventEnvelope<?> envelope, String handler) {
    await(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          Map<String, Object> row = inboxRow(envelope, handler);
          assertThat(row).as("inbox row of " + handler).isNotNull();
          assertThat(((Number) row.get("attempts")).intValue()).isPositive();
        });
  }

  // ------------------------------------------------------------------ fixtures

  /** Uploads a CV (text with scripted mention tokens) and waits until #3 is PROCESSED. */
  protected Upload uploadCv(JobSeekerId seeker, String text) {
    Upload u = deliverCv(seeker, text);
    awaitInbox(u.envelope(), ON_RESUME_UPLOADED, "PROCESSED");
    return u;
  }

  protected Upload deliverCv(JobSeekerId seeker, String text) {
    UUID resumeId = UUID.randomUUID();
    DocumentId doc = new DocumentId(UUID.randomUUID());
    extractor.put(doc, text);
    EventEnvelope<ResumeUploaded> env =
        envelopes.envelope(new ResumeUploaded(seeker, resumeId, doc, "pdf"));
    deliver(JOB_SEEKER_PROFILE, env);
    return new Upload(seeker, resumeId, doc, env);
  }

  /** Confirmed BC-04 profile of an eligible seeker with the given skills, no other data. */
  protected static ConfirmedSeekerProfile confirmedProfile(
      JobSeekerId seeker, long revision, SkillDto... skills) {
    return new ConfirmedSeekerProfile(
        seeker,
        "ACTIVE",
        2,
        true,
        "PUBLIC",
        List.of(),
        List.of(),
        List.of(skills),
        List.of(),
        new LocationDto("RAMALLAH", null),
        null,
        null,
        revision,
        null);
  }

  protected static SkillDto skillDto(String code, String importance) {
    return new SkillDto(code, importance, "HARD", "MANUAL", false);
  }

  // ------------------------------------------------------------------ rows

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  protected long outboxCount(String eventType, String aggregateId) {
    return count(
        "SELECT count(*) FROM cv_job_analysis.outbox WHERE event_type = ? AND aggregate_id = ?",
        eventType,
        aggregateId);
  }

  protected JsonNode outboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM cv_job_analysis.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  protected UUID parsedResumeIdOf(UUID resumeId) {
    return jdbc.sql("SELECT id FROM cv_job_analysis.parsed_resume WHERE resume_id = :r")
        .param("r", resumeId)
        .query(UUID.class)
        .single();
  }

  /**
   * Installs a trigger that makes every insert into {@code cv_job_analysis.outbox} of {@code
   * eventType} for {@code aggregateId} fail, so the surrounding transaction rolls back. Returns the
   * cleanup.
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION cv_job_analysis."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.event_type = '"
                + eventType
                + "' AND NEW.aggregate_id = '"
                + aggregateId
                + "' THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE INSERT ON cv_job_analysis.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " cv_job_analysis."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON cv_job_analysis.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS cv_job_analysis." + fn + "()").update();
    };
  }
}
