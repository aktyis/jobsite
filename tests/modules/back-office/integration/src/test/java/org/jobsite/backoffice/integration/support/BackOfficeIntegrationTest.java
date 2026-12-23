package org.jobsite.backoffice.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.backoffice.application.process.AdminFollowUpRetrier;
import org.jobsite.backoffice.application.process.VerificationQueueAgeMonitor;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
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
 * Base of the BC-14 integration tests (Foundations 10.5): one shared context ({@link
 * BackOfficeTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}), Flyway
 * schema {@code back_office} on the singleton PostgreSQL container, MockMvc with the real filter
 * chain. The follow-up retrier and the queue age monitor are NOT scheduled ({@code
 * jobsite.back-office.follow-up.enabled=false}, {@code
 * jobsite.back-office.verification-age.enabled=false}); tests drive {@link
 * AdminFollowUpRetrier#run()} and {@link VerificationQueueAgeMonitor#run()}; the kernel inbox and
 * outbox pollers run every 50 ms. These property names are part of the contract with the builder
 * (trace BC-14, builder contract).
 *
 * <p>State isolation. {@code admin_audit_entry} is insert-only (DB trigger): it is NEVER emptied,
 * so every test uses fresh random admin and target ids and filters by them; no test asserts an
 * absolute count of the table. Every other business table is emptied, the 18 seeded settings are
 * reset to their defaults from {@link SeedSettings}, extra settings are removed, the owner fakes
 * are reset. The {@code @Primary} test clock only ever moves forward.
 */
@SpringBootTest(
    classes = BackOfficeTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.back-office.follow-up.enabled=false",
      "jobsite.back-office.verification-age.enabled=false"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-14")
@Timeout(value = 300, unit = TimeUnit.SECONDS)
public abstract class BackOfficeIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "back_office";

  public static final ModuleId EMPLOYER = new ModuleId("employer");
  public static final ModuleId MATCHING = new ModuleId("matching");
  public static final ModuleId PARTNER_INTEGRATION = new ModuleId("partner-integration");

  public static final String ON_VERIFICATION_FAILED = "back-office.OnEmployerVerificationFailed";
  public static final String ON_VERIFIED = "back-office.OnEmployerVerified";
  public static final String ON_WEIGHTS_CHANGED = "back-office.OnMatchingWeightsChanged";
  public static final String ON_PARTNER_ONBOARDED = "back-office.OnPartnerOnboarded";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected ScriptedOwners owners;
  @Autowired protected AdminFollowUpRetrier retrier;
  @Autowired protected VerificationQueueAgeMonitor monitor;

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
    for (String table :
        new String[] {
          "system_setting_change",
          "moderation_case",
          "verification_queue_entry",
          "onboarded_partner",
          "admin_follow_up"
        }) {
      jdbc.sql("DELETE FROM " + SCHEMA + "." + table).update();
    }
    jdbc.sql("DELETE FROM " + SCHEMA + ".system_setting WHERE setting_key <> ALL (?)")
        .param(1, SeedSettings.ALL.keySet().toArray(new String[0]))
        .update();
    SeedSettings.ALL.forEach((key, seed) ->
        jdbc.sql(
                "UPDATE "
                    + SCHEMA
                    + ".system_setting SET value = ?, updated_by = NULL WHERE setting_key = ?")
            .param(1, seed.value())
            .param(2, key)
            .update());
    owners.reset();
  }

  /**
   * Waits (softly) until no inbox row is waiting for a handler. The shared {@code @Primary} test
   * clock stands still, so a FAILED row is due only when its retry time is not after the clock.
   */
  protected void awaitQuiet() {
    try {
      await(Duration.ofSeconds(20))
          .until(() ->
              count(
                      "SELECT count(*) FROM back_office.inbox WHERE status = 'RECEIVED' OR"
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

  // ------------------------------------------------------------------ delivery through the inbox

  protected <E extends IntegrationEvent> EventEnvelope<E> envelopeAt(Instant at, E event) {
    return new EnvelopeFactory(new MutableClock(at), envelopeIds).envelope(event);
  }

  protected <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return envelopeAt(clock.instant(), event);
  }

  /** Hands an envelope to the kernel transport as if relayed from {@code source}'s outbox. */
  protected void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  protected void deliverAndWait(ModuleId source, EventEnvelope<?> envelope, String handler) {
    deliver(source, envelope);
    await(Duration.ofSeconds(30)).until(() -> "PROCESSED".equals(inboxStatus(envelope, handler)));
  }

  protected String inboxStatus(EventEnvelope<?> envelope, String handler) {
    return jdbc.sql(
            "SELECT status FROM back_office.inbox WHERE event_id = :e AND handler_name = :h")
        .param("e", envelope.eventId())
        .param("h", handler)
        .query(String.class)
        .optional()
        .orElse(null);
  }

  // ------------------------------------------------------------------ rows

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  /** Audit rows of one admin (random per test, so the never-emptied table does not leak in). */
  protected long auditRowsOf(UUID admin) {
    return count("SELECT count(*) FROM back_office.admin_audit_entry WHERE admin_id = ?", admin);
  }

  protected long auditRowsOfTarget(String targetId) {
    return count(
        "SELECT count(*) FROM back_office.admin_audit_entry WHERE target_id = ?", targetId);
  }

  protected long outboxCount(String eventType, String aggregateId) {
    return count(
        "SELECT count(*) FROM back_office.outbox WHERE event_type = ? AND aggregate_id = ?",
        eventType,
        aggregateId);
  }

  protected JsonNode latestOutboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM back_office.outbox WHERE event_type = :t AND"
                    + " aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  /**
   * Installs a trigger that makes inserts into {@code back_office.outbox} of the event type fail;
   * the returned runnable removes it (call it in a {@code finally}). Used for the forced BO
   * rollback of T-BC14-I10 variant 2 and the all-or-nothing check of T-BC14-I04. Because the audit
   * rows of other tests are never removed, the trigger only fires for {@code adminId} (the
   * payload's adminId), so concurrent state of other tests cannot trip it.
   */
  protected Runnable failOutboxInsert(String eventType, UUID adminId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION back_office."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.event_type = '"
                + eventType
                + "' AND NEW.payload::text LIKE '%"
                + adminId
                + "%' THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE INSERT ON back_office.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " back_office."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON back_office.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS back_office." + fn + "()").update();
    };
  }

  // ------------------------------------------------------------------ REST

  /** The stub security header value: {@code <uuid>;roles=A,B;mfa=true|false}. */
  protected static String stubUser(UUID id, String roles, boolean mfa) {
    return id + ";roles=" + roles + ";mfa=" + mfa;
  }

  /** A fresh administrator (ADMIN with MFA); the id is random, see the isolation note. */
  protected static String admin(UUID id) {
    return stubUser(id, "ADMIN", true);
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

  protected Map<String, Object> row(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query().singleRow();
  }
}
