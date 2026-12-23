package org.jobsite.matching.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.matching.application.command.AdjustMatchingPolicy;
import org.jobsite.matching.application.process.RecalculationWorker;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.junit.jupiter.api.AfterEach;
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
 * Base of the BC-11 integration tests (Foundations §10.5): one shared context ({@link
 * MatchingTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}), Flyway
 * schema {@code matching} on the singleton PostgreSQL container, MockMvc with the real filter
 * chain. The recalculation worker and the weekly runner are NOT scheduled ({@code
 * worker.enabled=false}, {@code weekly-cron=-}): tests drive {@link
 * RecalculationWorker#runUntilIdle()} through {@link #settle()}; the kernel inbox and outbox
 * pollers run every 50 ms. These property names are part of the contract with the builder (trace
 * BC-11, builder contract).
 *
 * <p>State isolation. Every test starts from an empty set of business tables ({@link
 * #cleanSlate()}: everything except the policy tables, the inbox and the outbox) once the inbox is
 * quiet. A test that changes the platform policy goes through {@link #adjustPolicy} so that {@link
 * #resetPolicy()} restores the seed policy with a new version after it (an event-driven reset
 * through the module's own commands, never SQL on the policy tables).
 */
@SpringBootTest(
    classes = MatchingTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.matching.worker.enabled=false",
      "jobsite.matching.weekly-cron=-",
      "jobsite.matching.default-visibility=PUBLIC",
      "jobsite.matching.recalculation-chunk-size=200"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-11")
@Timeout(value = 300, unit = TimeUnit.SECONDS)
public abstract class MatchingIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "matching";

  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId JOB_POSTING = new ModuleId("job-posting");
  public static final ModuleId EMPLOYER = new ModuleId("employer");
  public static final ModuleId CV_JOB_ANALYSIS = new ModuleId("cv-job-analysis");
  public static final ModuleId ACTIVITY_TRACKING = new ModuleId("activity-tracking");
  public static final ModuleId APPLICATION_TRACKING = new ModuleId("application-tracking");
  public static final ModuleId MATCHING = new ModuleId("matching");

  public static final String ON_SEEKER_PROFILE = "matching.OnSeekerMatchingProfileUpdated";
  public static final String ON_JOB_PROFILE = "matching.OnJobRequirementProfileUpdated";
  public static final String ON_JOB_PUBLISHED = "matching.OnJobPublished";
  public static final String ON_JOB_PAUSED = "matching.OnJobPaused";
  public static final String ON_DELETION = "matching.OnAccountDeletionRequested";
  public static final String ON_SIGNAL = "matching.OnBehaviorSignalRecorded";
  public static final String ON_PREFERENCES = "matching.OnJobPreferencesChanged";
  public static final String ON_WEIGHTS_CHANGED = "matching.OnMatchingWeightsChanged";

  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad11"));
  public static final EducationLevel BACHELOR = new EducationLevel("BACHELOR", 3);

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  /**
   * Tables a test may rely on to be empty at its start (everything of the module but policy and
   * messaging).
   */
  private static final List<String> BUSINESS_TABLES =
      List.of(
          "match",
          "shortlist_entry",
          "shortlist_removed_seeker",
          "shortlist",
          "talent_pool_member",
          "talent_pool",
          "jqr_mandatory_skill",
          "job_qualification_requirement",
          "recommendation",
          "behavior_signal",
          "match_outcome",
          "recalculation_task",
          "weekly_batch_run",
          "seeker_matching_skill",
          "seeker_matching_location",
          "seeker_matching_view",
          "job_matching_view",
          "purged_seeker");

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected RecalculationWorker worker;
  @Autowired protected FakeUpstreamMatchingProfileReader profiles;
  @Autowired protected FakeUpstreamMembershipReader memberships;
  @Autowired protected FakeUpstreamTaxonomyReader taxonomy;

  private boolean policyChanged;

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
    profiles.reset();
    taxonomy.reset();
  }

  @AfterEach
  void resetPolicy() {
    if (!policyChanged) {
      return;
    }
    policyChanged = false;
    assertThat(
            commands
                .send(new AdjustMatchingPolicy(seedWeights(), 60, "it reset", ADMIN))
                .isSuccess())
        .as("policy reset")
        .isTrue();
    awaitOwnWeightsHandled();
    settle();
  }

  /**
   * Waits (softly) until no inbox row is waiting for a handler. The shared {@code @Primary} test
   * clock stands still, so a FAILED row is due only when its retry time is not after the clock, as
   * the inbox processor sees it; a test that wants to see a retry has to {@code clock.advance(..)}
   * and restore the clock with {@code clock.set(Instant.now())}.
   */
  protected void awaitQuiet() {
    try {
      await(Duration.ofSeconds(20))
          .until(() ->
              count(
                      "SELECT count(*) FROM matching.inbox WHERE status = 'RECEIVED' OR"
                          + " (status = 'FAILED' AND next_attempt_at <= ?)",
                      java.sql.Timestamp.from(clock.instant()))
                  == 0);
    } catch (org.awaitility.core.ConditionTimeoutException ignored) {
      // a leftover row of an earlier test must not fail this one
    }
  }

  protected static Map<MatchingCriterion, BigDecimal> seedWeights() {
    Map<MatchingCriterion, BigDecimal> m = new EnumMap<>(MatchingCriterion.class);
    m.put(MatchingCriterion.SKILLS, new BigDecimal("0.40"));
    m.put(MatchingCriterion.EXPERIENCE, new BigDecimal("0.20"));
    m.put(MatchingCriterion.EDUCATION, new BigDecimal("0.15"));
    m.put(MatchingCriterion.LOCATION, new BigDecimal("0.10"));
    m.put(MatchingCriterion.SALARY, new BigDecimal("0.10"));
    m.put(MatchingCriterion.TRAINING, new BigDecimal("0.05"));
    return m;
  }

  /**
   * Adjusts the platform policy through the command; the test's {@code @AfterEach} restores the
   * seed values.
   */
  protected Result<PolicyVersionNumber> adjustPolicy(
      Map<MatchingCriterion, BigDecimal> weights, int threshold, String reason) {
    policyChanged = true;
    return commands.send(new AdjustMatchingPolicy(weights, threshold, reason, ADMIN));
  }

  /**
   * For tests that change the policy by another route (a facade): {@link #resetPolicy()} restores
   * the seed.
   */
  protected void markPolicyChanged() {
    policyChanged = true;
  }

  /**
   * The module's own #18 handler has processed every #18 in the outbox (the relay is asynchronous).
   */
  protected void awaitOwnWeightsHandled() {
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(
                    count(
                        "SELECT count(*) FROM matching.inbox WHERE handler_name = ? AND"
                            + " status = 'PROCESSED'",
                        ON_WEIGHTS_CHANGED))
                .isEqualTo(
                    count(
                        "SELECT count(*) FROM matching.outbox WHERE event_type ="
                            + " 'MatchingWeightsChanged'")));
  }

  protected static <T> T assertSuccess(Result<T> result) {
    assertThat(result.isSuccess())
        .as(result.isSuccess() ? "" : result.error().code() + ": " + result.error().message())
        .isTrue();
    return result.value();
  }

  // ------------------------------------------------------------------ ids and actors

  protected static UUID newId() {
    return UUID.randomUUID();
  }

  protected static JobSeekerId newSeeker() {
    return new JobSeekerId(UUID.randomUUID());
  }

  protected static JobPostingId newJob() {
    return new JobPostingId(UUID.randomUUID());
  }

  protected static EmployerId newEmployer() {
    return new EmployerId(UUID.randomUUID());
  }

  /** A member of the employer, known to the BC-05 fake; returns its user account id. */
  protected UserAccountId member(EmployerId employer, String role) {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    memberships.add(user, employer, role);
    return user;
  }

  protected static Actor recruiterActor(UserAccountId user) {
    return TestActors.employerRecruiter(user);
  }

  protected static Actor ownerActor(UserAccountId user) {
    return TestActors.employerOwner(user);
  }

  protected static Actor seekerActor(JobSeekerId seeker) {
    return TestActors.jobSeeker(new UserAccountId(seeker.value()));
  }

  // ------------------------------------------------------------------ delivery through the inbox

  protected <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return new EnvelopeFactory(
            new MutableClock(
                java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS)),
            envelopeIds)
        .envelope(event);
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
            "SELECT status, attempts, last_error FROM matching.inbox"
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

  // ------------------------------------------------------------------ seeding through the events

  /**
   * A BC-09 seeker view with {@code years} of experience and nothing else (see the acceptance
   * Fixtures).
   */
  protected static SeekerMatchingProfileView seekerView(
      JobSeekerId seeker, int version, int years) {
    return new SeekerMatchingProfileView(
        seeker,
        version,
        new TaxonomyVersion(1),
        List.of(),
        null,
        List.of(),
        years,
        Map.of(),
        List.of(),
        null,
        List.of(),
        List.of());
  }

  /** A BC-09 job view requiring {@code minYears} of experience and nothing else. */
  protected static JobRequirementProfileView jobView(
      JobPostingId job, EmployerId employer, int version, int minYears) {
    return new JobRequirementProfileView(
        job,
        employer,
        version,
        new TaxonomyVersion(1),
        null,
        List.of(),
        null,
        List.of(),
        new ExperienceRange(minYears, null),
        null,
        null,
        null,
        List.of(),
        null,
        List.of());
  }

  /**
   * #12 for a seeker with {@code years} of experience (a centurion scores 100 against a 1-year
   * job).
   */
  protected void seedSeeker(JobSeekerId seeker, int years) {
    seedSeeker(seekerView(seeker, 1, years));
  }

  protected void seedSeeker(SeekerMatchingProfileView view) {
    profiles.put(view);
    deliverAndWait(
        CV_JOB_ANALYSIS,
        envelope(new SeekerMatchingProfileUpdated(view.jobSeekerId(), view.profileVersion())),
        ON_SEEKER_PROFILE);
  }

  /** #12 without waiting for the handler (bulk seeding); see {@link #awaitSeekerViews}. */
  protected void seedSeekerNoWait(SeekerMatchingProfileView view) {
    profiles.put(view);
    deliver(
        CV_JOB_ANALYSIS,
        envelope(new SeekerMatchingProfileUpdated(view.jobSeekerId(), view.profileVersion())));
  }

  protected void awaitSeekerViews(int expectedWithProfile, Duration atMost) {
    await(atMost)
        .untilAsserted(() ->
            assertThat(
                    count(
                        "SELECT count(*) FROM matching.seeker_matching_view WHERE profile_version"
                            + " > 0"))
                .isEqualTo(expectedWithProfile));
  }

  /** #22 then #13 for a published employer job requiring {@code minYears}. */
  protected void seedJob(JobPostingId job, EmployerId employer, int minYears) {
    publishJobEvents(job, employer, minYears, true);
  }

  /**
   * Same as {@link #seedJob} without waiting for the handlers (bulk seeding); see {@link
   * #awaitJobViews}.
   */
  protected void seedJobNoWait(JobPostingId job, EmployerId employer, int minYears) {
    publishJobEvents(job, employer, minYears, false);
  }

  private void publishJobEvents(JobPostingId job, EmployerId employer, int minYears, boolean wait) {
    profiles.put(jobView(job, employer, 1, minYears));
    EventEnvelope<JobPublished> published =
        envelope(
            new JobPublished(
                job,
                employer,
                PostingSourceType.EMPLOYER,
                java.time.Instant.now(),
                java.time.LocalDate.now().plusDays(30)));
    EventEnvelope<JobRequirementProfileUpdated> profile =
        envelope(new JobRequirementProfileUpdated(job, 1));
    if (wait) {
      deliverAndWait(JOB_POSTING, published, ON_JOB_PUBLISHED);
      deliverAndWait(CV_JOB_ANALYSIS, profile, ON_JOB_PROFILE);
    } else {
      deliver(JOB_POSTING, published);
      deliver(CV_JOB_ANALYSIS, profile);
    }
  }

  protected void awaitJobViews(int expectedWithProfile, Duration atMost) {
    await(atMost)
        .untilAsserted(() ->
            assertThat(
                    count(
                        "SELECT count(*) FROM matching.job_matching_view WHERE profile_version"
                            + " > 0 AND status_recommendable"))
                .isEqualTo(expectedWithProfile));
  }

  protected void deliverApplied(JobSeekerId seeker, JobPostingId job, EmployerId employer) {
    deliver(
        APPLICATION_TRACKING, envelope(new JobApplied(UUID.randomUUID(), seeker, job, employer)));
  }

  /** Runs the recalculation worker until the queue holds nothing due (follow-up tasks included). */
  protected void settle() {
    for (int round = 0; round < 20; round++) {
      awaitQuiet();
      worker.runUntilIdle();
      awaitQuiet();
      if (count("SELECT count(*) FROM matching.recalculation_task WHERE status = 'PENDING'") == 0) {
        return;
      }
    }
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
        "SELECT count(*) FROM matching.outbox WHERE event_type = ? AND aggregate_id = ?",
        eventType,
        aggregateId);
  }

  protected JsonNode latestOutboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM matching.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  /**
   * Installs a trigger that makes inserts into {@code matching.outbox} of the type and aggregate
   * fail.
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION matching."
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
                + " BEFORE INSERT ON matching.outbox FOR EACH ROW EXECUTE FUNCTION matching."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON matching.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS matching." + fn + "()").update();
    };
  }

  // ------------------------------------------------------------------ REST

  protected static String stubUser(UUID id, String roles, boolean mfa) {
    return id + ";roles=" + roles + ";mfa=" + mfa;
  }

  protected static String stubUser(UserAccountId id, String roles) {
    return stubUser(id.value(), roles, false);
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

  protected List<UUID> uuids(List<?> values) {
    List<UUID> out = new ArrayList<>();
    values.forEach(v -> out.add(UUID.fromString(v.toString())));
    return out;
  }
}
