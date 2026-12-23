package org.jobsite.jobposting.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobposting.application.command.CreateJobPostingCommand;
import org.jobsite.jobposting.application.command.PublishJobPostingCommand;
import org.jobsite.jobposting.application.process.EmployerPostingPauseWorker;
import org.jobsite.jobposting.application.process.JobExpiryRunner;
import org.jobsite.jobposting.application.process.RetiredCodeFlagWorker;
import org.jobsite.jobposting.contracts.api.JobPostingAdminReader;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.junit.jupiter.api.AfterEach;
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
 * Base of the BC-07 integration tests (Foundations §10.5): one shared context ({@link
 * JobPostingTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}), Flyway
 * schema {@code job_posting} on the singleton PostgreSQL container, MockMvc with the real filter
 * chain. Schedulers are disabled ({@code expiry.cron=-}) or pushed out to 24 hours, so tests drive
 * {@link JobExpiryRunner}, {@link EmployerPostingPauseWorker} and {@link RetiredCodeFlagWorker}
 * themselves. Tests isolate themselves with fresh employer, user and partner IDs.
 */
@SpringBootTest(
    classes = JobPostingTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.jobposting.zone=Asia/Hebron",
      "jobsite.jobposting.expiry.cron=-",
      "jobsite.jobposting.expiry.batch=100",
      "jobsite.jobposting.employer-pause.delay=PT24H",
      "jobsite.jobposting.employer-pause.batch=50",
      "jobsite.jobposting.retired-code-flag.delay=PT24H",
      "jobsite.jobposting.retired-code-flag.batch=50"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-07")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class JobPostingIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final ZoneId ZONE = ZoneId.of("Asia/Hebron");
  public static final ModuleId PARTNER_INTEGRATION = new ModuleId("partner-integration");
  public static final ModuleId EMPLOYER = new ModuleId("employer");
  public static final String IMPORT_HANDLER = "job-posting.JobImportedFromPartnerSubscriber";
  public static final String DEACTIVATED_HANDLER = "job-posting.EmployerDeactivatedSubscriber";
  public static final String SOURCE_NAME = "samplejobsite.ps";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  /** An employer with its OWNER member (known to the BC-05 fake). */
  public record Emp(EmployerId employerId, UserAccountId owner) {
    public Actor actor() {
      return TestActors.employerOwner(owner);
    }
  }

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected FakeUpstreamMembershipReader memberships;
  @Autowired protected FakeUpstreamProfileReader profiles;
  @Autowired protected FakeUpstreamTaxonomyReader taxonomy;
  @Autowired protected JobPostingReader reader;
  @Autowired protected JobPostingModerationApi moderation;
  @Autowired protected JobPostingAdminReader adminReader;
  @Autowired protected JobPostingSchemaCompliance compliance;
  @Autowired protected JobPostingRepository repository;
  @Autowired protected JobExpiryRunner expiryRunner;
  @Autowired protected EmployerPostingPauseWorker pauseWorker;
  @Autowired protected RetiredCodeFlagWorker flagWorker;

  protected final EnvelopeFactory envelopes = new EnvelopeFactory();

  @AfterEach
  void resetTaxonomy() {
    taxonomy.reset();
  }

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  protected LocalDate today() {
    return LocalDate.ofInstant(clock.instant(), ZONE);
  }

  protected Form form() {
    return new Form(today().plusDays(30));
  }

  protected Emp newEmployer() {
    EmployerId e = new EmployerId(UUID.randomUUID());
    UserAccountId owner = new UserAccountId(UUID.randomUUID());
    memberships.add(owner, e, "OWNER");
    profiles.name(e, "IT Employer " + e.value().toString().substring(0, 8));
    return new Emp(e, owner);
  }

  protected JobPostingId createDraft(Emp e, Form f) {
    return assertSuccess(commands.send(new CreateJobPostingCommand(e.actor(), f.details())));
  }

  protected JobPostingId createActive(Emp e, Form f) {
    JobPostingId id = createDraft(e, f);
    assertSuccess(commands.send(new PublishJobPostingCommand(e.actor(), id)));
    return id;
  }

  protected JobPostingId createActive(Emp e) {
    return createActive(e, form());
  }

  // ------------------------------------------------------------------ partner import (#35)

  protected CanonicalJobPosting canonical(String ref) {
    return new CanonicalJobPosting(
        "Accountant",
        "Keep the books of a growing trading company.",
        Language.EN,
        today(),
        today().plusDays(30),
        List.of("FULL_TIME"),
        "Partner Trading Co",
        new CanonicalLocation(FakeUpstreamTaxonomyReader.HEBRON, FakeUpstreamTaxonomyReader.DURA),
        null,
        null,
        List.of(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        URI.create("https://samplejobsite.ps/jobs/" + ref),
        ref);
  }

  protected EventEnvelope<JobImportedFromPartner> imported(
      PartnerId partner, String ref, CanonicalJobPosting job) {
    return envelopes.envelope(
        new JobImportedFromPartner(partner, ref, job, job.url(), SOURCE_NAME));
  }

  /** Hands an envelope to the kernel transport as if relayed from {@code source}'s outbox. */
  protected void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  protected Map<String, Object> inboxRow(EventEnvelope<?> envelope, String handler) {
    return jdbc
        .sql(
            "SELECT status, attempts, last_error FROM job_posting.inbox"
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

  protected UUID partnerPostingId(PartnerId partner, String ref) {
    return jdbc.sql(
            "SELECT id FROM job_posting.job_posting WHERE partner_id = :p AND external_job_ref = :r")
        .param("p", partner.value())
        .param("r", ref)
        .query(UUID.class)
        .optional()
        .orElse(null);
  }

  // ------------------------------------------------------------------ rows

  /** A nullable column of {@code job_posting.job_posting}. */
  protected Object postingColumn(JobPostingId id, String column) {
    return jdbc.sql("SELECT " + column + " FROM job_posting.job_posting WHERE id = :id")
        .param("id", id.value())
        .query()
        .optionalValue()
        .orElse(null);
  }

  protected String status(JobPostingId id) {
    return (String) postingColumn(id, "status");
  }

  protected long outboxCount(String eventType, JobPostingId id) {
    return jdbc.sql(
            "SELECT count(*) FROM job_posting.outbox WHERE event_type = :t AND aggregate_id = :a")
        .param("t", eventType)
        .param("a", id.value().toString())
        .query(Long.class)
        .single();
  }

  protected JsonNode outboxPayload(String eventType, JobPostingId id) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM job_posting.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", id.value().toString())
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  /**
   * Installs a trigger that makes every insert into {@code job_posting.outbox} of {@code eventType}
   * for {@code aggregateId} fail, so the surrounding transaction rolls back. Returns the cleanup.
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION job_posting."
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
                + " BEFORE INSERT ON job_posting.outbox FOR EACH ROW EXECUTE FUNCTION job_posting."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON job_posting.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS job_posting." + fn + "()").update();
    };
  }

  // ------------------------------------------------------------------ REST

  protected static String stubUser(UserAccountId id, String roles, boolean mfa) {
    return id.value() + ";roles=" + roles + ";mfa=" + mfa;
  }

  protected static String owner(Emp e) {
    return stubUser(e.owner(), "EMPLOYER_OWNER", false);
  }

  protected static String admin() {
    return stubUser(new UserAccountId(UUID.randomUUID()), "ADMIN", true);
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

  // ------------------------------------------------------------------ results

  protected static String describe(Result<?> r) {
    return r.isSuccess()
        ? "Success(" + r.value() + ")"
        : "Failure(" + r.error().code() + ": " + r.error().message() + ")";
  }

  protected static <T> T assertSuccess(Result<T> r) {
    assertThat(r.isSuccess()).as("expected Success but was %s", describe(r)).isTrue();
    return r.value();
  }

  protected static void assertFailure(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected Failure(%s) but was %s", code, describe(r)).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }
}
