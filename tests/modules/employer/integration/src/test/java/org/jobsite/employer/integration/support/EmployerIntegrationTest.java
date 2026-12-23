package org.jobsite.employer.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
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
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.application.process.VerificationAutoCheckWorker;
import org.jobsite.employer.application.process.VerificationStatusReconciler;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.employer.contracts.api.EmployerAdminReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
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

/**
 * Base of the BC-05 integration tests (Foundations §10.5): one shared context ({@link
 * EmployerTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}), Flyway per
 * module schema on the singleton PostgreSQL container, MockMvc with the real filter chain. The
 * schedulers are pushed out to 24 hours so tests drive {@link VerificationAutoCheckWorker} and
 * {@link VerificationStatusReconciler} themselves. Tests isolate themselves with fresh company IDs.
 */
@SpringBootTest(
    classes = EmployerTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.adapters.government-registry=stub",
      "jobsite.employer.verification.auto-check-delay=PT24H",
      "jobsite.employer.verification.reconcile-interval=PT24H",
      "jobsite.employer.verification.auto-check-batch=20",
      "jobsite.employer.verification.registry-timeout=PT3S",
      "jobsite.employer.verification.claim-lease=PT60S",
      "jobsite.employer.signed-url-ttl=PT5M",
      "jobsite.employer.contact-url=/contact",
      "jobsite.employer.recovery-url=/account/recovery"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-05")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class EmployerIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final ModuleId IDENTITY_ACCESS = new ModuleId("identity-access");
  public static final String ACTIVATION_HANDLER = "employer.UserAccountActivatedHandler";
  public static final String PASSWORD = "Passw0rd!";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  /** A registered employer, its first OWNER (from employer_membership) and its company ID. */
  public record Registered(EmployerId employerId, UserAccountId owner, String companyId) {
    public Actor ownerActor() {
      return TestActors.employerOwner(owner);
    }
  }

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected FakeIdentityProvider iam;
  @Autowired protected FakeUpstreamDocumentStore dls;
  @Autowired protected RegistrySpy registry;
  @Autowired protected EmployerMembershipReader membershipReader;
  @Autowired protected VerificationOfficerCommands officer;
  @Autowired protected EmployerVerificationReader verificationReader;
  @Autowired protected EmployerAdminCommands adminCommands;
  @Autowired protected EmployerAdminReader adminReader;
  @Autowired protected VerificationAutoCheckWorker worker;
  @Autowired protected VerificationStatusReconciler reconciler;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;

  protected final EnvelopeFactory envelopes = new EnvelopeFactory();

  /**
   * Requests left AUTO_CHECK_PENDING by earlier tests are leased far into the future, so a worker
   * run (batch 20) always reaches the current test's request (test audit N-2).
   */
  @BeforeEach
  void parkLeftoverRequests() {
    jdbc.sql(
            "UPDATE employer.verification_request SET claimed_until = :u"
                + " WHERE state = 'AUTO_CHECK_PENDING'")
        .param("u", Timestamp.from(clock.instant().plus(Duration.ofDays(3650))))
        .update();
  }

  @AfterEach
  void resetFakes() {
    iam.reset();
    dls.reset();
  }

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  protected static String newCompanyId() {
    return "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
  }

  protected static String newMobile() {
    return String.format(
        "+9705%08d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 100_000_000L));
  }

  protected static RegisterEmployerCommand registration(String companyId) {
    return new RegisterEmployerCommand(
        "Acme " + companyId,
        companyId.toLowerCase(Locale.ROOT) + "@acme.test",
        newMobile(),
        companyId,
        "R" + companyId,
        "V" + companyId,
        PASSWORD.toCharArray(),
        Language.EN);
  }

  protected Registered register(String companyId) {
    Result<EmployerId> r = commands.send(registration(companyId));
    EmployerId id = assertSuccess(r);
    UUID owner =
        jdbc.sql(
                "SELECT user_account_id FROM employer.employer_membership"
                    + " WHERE employer_id = :e AND role = 'OWNER'")
            .param("e", id.value())
            .query(UUID.class)
            .single();
    return new Registered(id, new UserAccountId(owner), companyId);
  }

  protected EventEnvelope<UserAccountActivated> activation(UserAccountId account) {
    return envelopes.envelope(
        new UserAccountActivated(account, AccountType.EMPLOYER, Instant.now()));
  }

  protected void deliver(EventEnvelope<?> envelope) {
    transport.deliver(IDENTITY_ACCESS, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  /** #45 through the kernel inbox; waits for ACTIVE and for the request opened by own #20. */
  protected Registered registerActive(String companyId) {
    Registered r = register(companyId);
    deliver(activation(r.owner()));
    await(Duration.ofSeconds(20))
        .until(() -> "ACTIVE".equals(employerColumn(r.employerId(), "status")));
    await(Duration.ofSeconds(20)).until(() -> requestState(r.employerId()) != null);
    return r;
  }

  /** ACTIVE with the request in MANUAL_REVIEW after one worker run (stub registry). */
  protected Registered registerManualReview(String companyId) {
    Registered r = registerActive(companyId);
    worker.runOnce();
    assertThat(requestState(r.employerId())).isEqualTo("MANUAL_REVIEW");
    return r;
  }

  protected Object employerColumn(EmployerId id, String column) {
    return jdbc.sql("SELECT " + column + " FROM employer.employer WHERE id = :id")
        .param("id", id.value())
        .query()
        .optionalValue()
        .orElse(null);
  }

  /** State of the latest request of the employer, or null. */
  protected String requestState(EmployerId id) {
    return jdbc.sql(
            "SELECT state FROM employer.verification_request WHERE employer_id = :e"
                + " ORDER BY opened_at DESC LIMIT 1")
        .param("e", id.value())
        .query(String.class)
        .optional()
        .orElse(null);
  }

  protected UUID latestRequestId(EmployerId id) {
    return jdbc.sql(
            "SELECT id FROM employer.verification_request WHERE employer_id = :e"
                + " ORDER BY opened_at DESC LIMIT 1")
        .param("e", id.value())
        .query(UUID.class)
        .single();
  }

  protected long outboxCount(String eventType, EmployerId id) {
    return jdbc.sql(
            "SELECT count(*) FROM employer.outbox WHERE event_type = :t AND aggregate_id = :a")
        .param("t", eventType)
        .param("a", id.value().toString())
        .query(Long.class)
        .single();
  }

  protected JsonNode outboxPayload(String eventType, EmployerId id) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM employer.outbox WHERE event_type = :t AND aggregate_id = :a"
                    + " ORDER BY position DESC LIMIT 1")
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
   * Installs a trigger that makes every insert into {@code employer.outbox} of {@code eventType}
   * for {@code employerId} fail, so the surrounding transaction rolls back (I05, I09). Returns the
   * statement that drops it.
   */
  protected Runnable failOutboxInsert(String eventType, EmployerId employerId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION employer."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.event_type = '"
                + eventType
                + "' AND NEW.aggregate_id = '"
                + employerId.value()
                + "' THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE INSERT ON employer.outbox FOR EACH ROW EXECUTE FUNCTION employer."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON employer.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS employer." + fn + "()").update();
    };
  }

  protected static String stubUser(UserAccountId id, String roles, boolean mfa) {
    return id.value() + ";roles=" + roles + ";mfa=" + mfa;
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
