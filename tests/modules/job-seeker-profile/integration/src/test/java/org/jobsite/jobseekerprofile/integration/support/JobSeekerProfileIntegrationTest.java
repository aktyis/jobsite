package org.jobsite.jobseekerprofile.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobseekerprofile.application.command.EditProfileSectionCommand;
import org.jobsite.jobseekerprofile.application.command.RegisterJobSeekerCommand;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base of the BC-04 integration tests (Foundations §10.5): one shared context ({@link
 * JobSeekerProfileTestApplication}, profile {@code it}, stub security with the {@code X-Stub-User}
 * header), Flyway per module schema on the singleton PostgreSQL container, MockMvc with the real
 * filter chain, the kernel relay and inbox polling every 50 ms. Upstream events are delivered
 * through the kernel {@link MessageTransport} as one outbox record of the source module (as BC-03
 * {@code PurgeDeliveryIT} does). Tests isolate themselves with fresh contact data; the scheduler
 * intervals are 24 h so that the reconciler and the retired-skill worker run only when a test calls
 * them.
 */
@SpringBootTest(
    classes = JobSeekerProfileTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.jobseeker.public-profile-base-url="
          + JobSeekerProfileIntegrationTest.PUBLIC_BASE_URL,
      "jobsite.jobseeker.registration.login-url=https://jobsite.example/login",
      "jobsite.jobseeker.registration.recovery-url=https://jobsite.example/recover",
      "jobsite.jobseeker.deletion.ack-timeout=PT72H",
      "jobsite.jobseeker.deletion.retry-interval=PT24H",
      "jobsite.jobseeker.deletion.escalate-after=P7D",
      "jobsite.jobseeker.deletion.legal-deadline=P30D",
      "jobsite.jobseeker.deletion.reconcile-interval=PT24H",
      "jobsite.jobseeker.retired-skill-worker-interval=PT24H"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-04")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class JobSeekerProfileIntegrationTest {

  public static final String PUBLIC_BASE_URL = "https://jobsite.example";
  public static final String SCHEMA = "job_seeker_profile";
  public static final String STUB_HEADER = "X-Stub-User";
  public static final String PASSWORD = "Str0ng!Passw0rd";
  public static final ModuleId IAM = new ModuleId("identity-access");
  public static final ModuleId JSP = new ModuleId("job-seeker-profile");

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());
  private static final AtomicInteger MOBILES =
      new AtomicInteger(ThreadLocalRandom.current().nextInt(5_000_000));

  @Autowired protected JdbcClient jdbc;
  @Autowired protected DataSource dataSource;
  @Autowired protected CommandBus commandBus;
  @Autowired protected QueryBus queryBus;
  @Autowired protected MessageTransport transport;
  @Autowired protected SeekerProfileReader profileReader;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected MutableClock clock;
  @Autowired protected StubIdentityProvider identityProvider;
  @Autowired protected StubDocumentStore documentStore;
  @Autowired protected StubParsedResumeReader parsedResumeReader;

  protected final EnvelopeFactory envelopes = new EnvelopeFactory();

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  // ---------------------------------------------------------------- unique test data

  /** A fresh valid Palestinian mobile, unique within the run. */
  protected static String newMobile() {
    return "+97059" + String.format("%07d", MOBILES.getAndIncrement() % 10_000_000);
  }

  protected static String newEmail() {
    return "it-" + UUID.randomUUID() + "@example.ps";
  }

  // ---------------------------------------------------------------- seeding through use cases

  protected RegisterJobSeekerCommand registration(String email, String mobile) {
    return new RegisterJobSeekerCommand(
        "Lina", "Haddad", email, mobile, PASSWORD.toCharArray(), Gender.FEMALE, Language.AR);
  }

  protected Result<JobSeekerId> register(String email, String mobile) {
    return commandBus.send(registration(email, mobile));
  }

  protected JobSeekerId givenRegistered(String email, String mobile) {
    return assertSuccess(register(email, mobile));
  }

  /** Delivers one event of {@code source} through the kernel transport; returns its envelope. */
  protected <E extends IntegrationEvent> EventEnvelope<E> deliver(ModuleId source, E event) {
    EventEnvelope<E> envelope = envelopes.envelope(event);
    deliver(source, envelope);
    return envelope;
  }

  protected void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  /** Registers and activates through #45 from BC-01, waiting for the inbox. */
  protected JobSeekerId givenActiveSeeker() {
    return givenActiveSeeker(newEmail(), newMobile());
  }

  protected JobSeekerId givenActiveSeeker(String email, String mobile) {
    JobSeekerId id = givenRegistered(email, mobile);
    deliver(
        IAM,
        new UserAccountActivated(
            new UserAccountId(id.value()), AccountType.SEEKER, clock.instant()));
    await(Duration.ofSeconds(20)).until(() -> "ACTIVE".equals(accountStatus(id)));
    return id;
  }

  protected void givenSection(JobSeekerId id, ProfileSection section, SectionData data) {
    assertSuccess(commandBus.send(new EditProfileSectionCommand(id, section, data)));
  }

  // ---------------------------------------------------------------- database reads

  protected String accountStatus(JobSeekerId id) {
    return jdbc.sql("SELECT account_status FROM job_seeker_profile.job_seeker WHERE id = :id")
        .param("id", id.value())
        .query(String.class)
        .optional()
        .orElse(null);
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  /** Outbox rows of the seeker in position order. */
  protected List<Map<String, Object>> outbox(JobSeekerId id) {
    return jdbc.sql(
            "SELECT position, event_id, event_type, event_version, aggregate_type, aggregate_id,"
                + " correlation_id, causation_id, payload::text AS payload"
                + " FROM job_seeker_profile.outbox WHERE aggregate_id = :a ORDER BY position")
        .param("a", id.value().toString())
        .query()
        .listOfRows();
  }

  protected List<Map<String, Object>> outbox(JobSeekerId id, String eventType) {
    return outbox(id).stream().filter(r -> eventType.equals(r.get("event_type"))).toList();
  }

  protected List<String> outboxTypes(JobSeekerId id) {
    return outbox(id).stream().map(r -> (String) r.get("event_type")).toList();
  }

  protected String inboxStatus(UUID eventId, String handler) {
    return jdbc.sql(
            "SELECT status FROM job_seeker_profile.inbox WHERE event_id = :e AND handler_name = :h")
        .param("e", eventId)
        .param("h", handler)
        .query(String.class)
        .optional()
        .orElse(null);
  }

  /** Installs a trigger that makes every insert into the BC-04 outbox fail; returns the remover. */
  protected AutoCloseable failingOutbox(String name) {
    jdbc.sql(
            "CREATE OR REPLACE FUNCTION job_seeker_profile."
                + name
                + "() RETURNS trigger LANGUAGE plpgsql AS"
                + " $$ BEGIN RAISE EXCEPTION '"
                + name
                + " injected failure'; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + name
                + " BEFORE INSERT ON job_seeker_profile.outbox"
                + " FOR EACH ROW EXECUTE FUNCTION job_seeker_profile."
                + name
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + name + " ON job_seeker_profile.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS job_seeker_profile." + name + "()").update();
    };
  }

  // ---------------------------------------------------------------- HTTP

  protected static String seekerHeader(JobSeekerId id) {
    return id.value() + ";roles=JOB_SEEKER";
  }

  protected static String employerHeader() {
    return UUID.randomUUID() + ";roles=EMPLOYER_RECRUITER";
  }

  protected static String adminHeader(boolean mfa) {
    return UUID.randomUUID() + ";roles=ADMIN;mfa=" + mfa;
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

  // ---------------------------------------------------------------- results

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
