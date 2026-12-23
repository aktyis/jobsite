package org.jobsite.applicationtracking.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.applicationtracking.application.command.ApplyToJob;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.process.ApplicationClosureWorker;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.applicationtracking.domain.repository.ApplicationRepository;
import org.jobsite.applicationtracking.domain.repository.ProfileSnapshotRepository;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Base of the BC-13 integration tests (Foundations §10.5): one shared context ({@link
 * ApplicationTrackingTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}),
 * Flyway schema {@code application_tracking} on the singleton PostgreSQL container, MockMvc with
 * the real filter chain. The closure worker is NOT scheduled ({@code
 * jobsite.application-tracking.closure.enabled=false}): tests drive {@link
 * ApplicationClosureWorker#runOnce()} through {@link #runClosure()}; the kernel inbox and outbox
 * pollers run every 50 ms. These property names are part of the contract with the builder (trace
 * BC-13, builder contract).
 *
 * <p>State isolation. Every test starts from an empty set of business tables ({@link
 * #cleanSlate()}: everything of the schema but the inbox and the outbox) once the inbox is quiet,
 * and the upstream fakes are reset. The {@code @Primary} test clock only ever moves forward: no
 * test sets it back, and every time a test asserts is read from it ({@code clock.instant()}), so a
 * row, an envelope and an expectation can never disagree on "now".
 */
@SpringBootTest(
    classes = ApplicationTrackingTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.application-tracking.closure.enabled=false"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-13")
@Timeout(value = 300, unit = TimeUnit.SECONDS)
public abstract class ApplicationTrackingIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "application_tracking";

  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId JOB_POSTING = new ModuleId("job-posting");

  public static final String ON_JOB_EXPIRED = "application-tracking.OnJobExpired";
  public static final String ON_JOB_SUSPENDED = "application-tracking.OnJobSuspended";
  public static final String ON_DELETION = "application-tracking.OnAccountDeletionRequested";
  public static final String ON_DEACTIVATED = "application-tracking.OnJobSeekerDeactivated";
  public static final String ON_REACTIVATED = "application-tracking.OnJobSeekerReactivated";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  /** Business tables in delete order (children first); inbox and outbox are never emptied. */
  private static final List<String> BUSINESS_TABLES =
      List.of(
          "application_status_change",
          "profile_snapshot",
          "application",
          "pending_job_closure",
          "applicant_visibility",
          "purged_seeker");

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected ApplicationClosureWorker worker;
  @Autowired protected ApplicationRepository applicationRepository;
  @Autowired protected ProfileSnapshotRepository snapshotRepository;
  @Autowired protected ApplicationReadRepository readRepository;
  @Autowired protected FakeUpstreamJobPostingReader jobsUpstream;
  @Autowired protected FakeUpstreamSeekerProfileReader profilesUpstream;
  @Autowired protected FakeUpstreamMembershipReader membershipsUpstream;
  @Autowired protected FakeUpstreamEmployerProfileReader employersUpstream;
  @Autowired protected FakeUpstreamDocumentStore documentsUpstream;

  private final SequentialIdGenerator envelopeIds =
      new SequentialIdGenerator(
          ThreadLocalRandom.current().nextLong(1L << 32, 1L << 56) & ~0xFFFFL);

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  // ------------------------------------------------------------------ isolation

  @BeforeEach
  void cleanSlate() {
    awaitQuiet();
    for (String table : BUSINESS_TABLES) {
      jdbc.sql("DELETE FROM " + SCHEMA + "." + table).update();
    }
    FakeUpstreamJobPostingReader.reset();
    FakeUpstreamSeekerProfileReader.reset();
    FakeUpstreamMembershipReader.reset();
    FakeUpstreamEmployerProfileReader.reset();
    FakeUpstreamDocumentStore.reset();
  }

  /**
   * Waits (softly) until no inbox row is waiting for a handler. The shared {@code @Primary} test
   * clock stands still, so a FAILED row is due only when its retry time is not after the clock, as
   * the inbox processor sees it; a test that wants to see a retry advances the clock.
   */
  protected void awaitQuiet() {
    try {
      await(Duration.ofSeconds(20))
          .until(() ->
              count(
                      "SELECT count(*) FROM application_tracking.inbox WHERE status = 'RECEIVED' OR"
                          + " (status = 'FAILED' AND next_attempt_at <= ?)",
                      Timestamp.from(clock.instant()))
                  == 0);
    } catch (org.awaitility.core.ConditionTimeoutException ignored) {
      // a leftover row of an earlier test must not fail this one
    }
  }

  protected static <T> T assertSuccess(Result<T> result) {
    assertThat(result.isSuccess())
        .as(result.isSuccess() ? "" : result.error().code() + ": " + result.error().message())
        .isTrue();
    return result.value();
  }

  // ------------------------------------------------------------------ ids and actors

  protected static JobSeekerId newSeeker() {
    return new JobSeekerId(UUID.randomUUID());
  }

  protected static JobPostingId newJob() {
    return new JobPostingId(UUID.randomUUID());
  }

  protected static EmployerId newEmployer() {
    return new EmployerId(UUID.randomUUID());
  }

  protected static DocumentId newDocument() {
    return new DocumentId(UUID.randomUUID());
  }

  protected static Actor seekerActor(JobSeekerId seeker) {
    return TestActors.jobSeeker(new UserAccountId(seeker.value()));
  }

  /** A member of the employer known to the BC-05 fake; returns its user account id. */
  protected UserAccountId member(EmployerId employer, String role) {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    membershipsUpstream.add(user, employer, role);
    return user;
  }

  protected static Actor recruiterActor(UserAccountId user) {
    return TestActors.employerRecruiter(user);
  }

  // ------------------------------------------------------------------ upstream fixtures

  /** An ACTIVE employer job in the BC-07 fake; the employer gets a BC-05 profile name. */
  protected JobPostingId givenJob(EmployerId employer, String title) {
    JobPostingId job = newJob();
    jobsUpstream.put(FakeUpstreamJobPostingReader.employerJob(job, employer, title));
    employersUpstream.put(employer, "Employer " + employer.value().toString().substring(0, 8));
    return job;
  }

  protected JobPostingId givenJob(EmployerId employer) {
    return givenJob(employer, "IT job title");
  }

  /** An ACTIVE confirmed profile with a CV known to the BC-03 fake. */
  protected DocumentId givenProfile(JobSeekerId seeker) {
    DocumentId cv = newDocument();
    profilesUpstream.put(FakeUpstreamSeekerProfileReader.profile(seeker, "ACTIVE", 4L, cv));
    documentsUpstream.put(cv, URI.create("https://files.example/cv/" + cv.value() + "?sig=it"));
    return cv;
  }

  // ------------------------------------------------------------------ commands

  protected ApplicationId apply(JobSeekerId seeker, JobPostingId job) {
    ApplyOutcome outcome = assertSuccess(commands.send(new ApplyToJob(job, seekerActor(seeker))));
    assertThat(outcome).isInstanceOf(ApplyOutcome.Submitted.class);
    return ((ApplyOutcome.Submitted) outcome).applicationId();
  }

  protected void open(ApplicationId id, Actor employerUser) {
    assertSuccess(commands.send(new OpenApplication(id, employerUser)));
  }

  protected void change(ApplicationId id, ApplicationStatus target, Actor employerUser) {
    assertSuccess(commands.send(new ChangeApplicationStatus(id, target, employerUser)));
  }

  /** Runs the closure worker until the work table is empty (at most five ticks). */
  protected void runClosure() {
    for (int tick = 0; tick < 5; tick++) {
      worker.runOnce();
      if (count("SELECT count(*) FROM application_tracking.pending_job_closure") == 0) {
        return;
      }
    }
  }

  // ------------------------------------------------------------------ delivery through the inbox

  protected <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return envelopeAt(clock.instant(), event);
  }

  /** An envelope whose occurredAt is {@code at}: the visibility guard compares these times. */
  protected <E extends IntegrationEvent> EventEnvelope<E> envelopeAt(Instant at, E event) {
    return new EnvelopeFactory(new MutableClock(at), envelopeIds).envelope(event);
  }

  /** Hands an envelope to the kernel transport as if relayed from {@code source}'s outbox. */
  protected void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  protected void deliverAndWait(ModuleId source, EventEnvelope<?> envelope, String handler) {
    deliver(source, envelope);
    await(Duration.ofSeconds(30)).until(() -> "PROCESSED".equals(inboxStatus(envelope, handler)));
  }

  protected Map<String, Object> inboxRow(EventEnvelope<?> envelope, String handler) {
    return jdbc
        .sql(
            "SELECT status, attempts, last_error FROM application_tracking.inbox"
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
        "SELECT count(*) FROM application_tracking.outbox WHERE event_type = ? AND aggregate_id ="
            + " ?",
        eventType,
        aggregateId);
  }

  protected JsonNode latestOutboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM application_tracking.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  /**
   * Installs a trigger that makes inserts into {@code application_tracking.outbox} of the type and
   * aggregate fail; the returned runnable removes it (call it in a {@code finally}).
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION application_tracking."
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
                + " BEFORE INSERT ON application_tracking.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " application_tracking."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON application_tracking.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS application_tracking." + fn + "()").update();
    };
  }

  /** A raw {@code application} row (package §11 columns), for the tests that seed in bulk. */
  protected void insertApplication(
      UUID id,
      UUID seeker,
      UUID job,
      UUID employer,
      String status,
      boolean purged,
      Instant submittedAt) {
    jdbc.sql(
            "INSERT INTO application_tracking.application (id, job_seeker_id, job_posting_id,"
                + " employer_id, status, submitted_at, last_status_change_at, job_title,"
                + " job_title_language, purged, version) VALUES (?, ?, ?, ?, ?, ?, ?, 'T', 'EN',"
                + " ?, 0)")
        .param(1, id)
        .param(2, seeker)
        .param(3, job)
        .param(4, employer)
        .param(5, status)
        .param(6, Timestamp.from(submittedAt))
        .param(7, Timestamp.from(submittedAt))
        .param(8, purged)
        .update();
  }

  // ------------------------------------------------------------------ REST

  protected static String stubUser(UUID id, String roles) {
    return id + ";roles=" + roles + ";mfa=false";
  }

  protected static String stubUser(UserAccountId id, String roles) {
    return stubUser(id.value(), roles);
  }

  protected JsonNode body(MockHttpServletResponse response) throws Exception {
    return objectMapper.readTree(response.getContentAsByteArray());
  }

  protected void assertProblem(MockHttpServletResponse response, int status, String code)
      throws Exception {
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
    assertThat(response.getContentType()).startsWith("application/problem+json");
    assertThat(body(response).path("code").asText()).isEqualTo(code);
  }
}
