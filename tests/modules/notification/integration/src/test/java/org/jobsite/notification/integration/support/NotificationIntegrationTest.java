package org.jobsite.notification.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.notification.application.process.DeletionSnapshotSweeper;
import org.jobsite.notification.application.process.DeliveryWorker;
import org.jobsite.notification.application.process.DigestScheduler;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.repository.DeletionConfirmationRepository;
import org.jobsite.notification.domain.repository.DeliveryRepository;
import org.jobsite.notification.domain.repository.DigestItemRepository;
import org.jobsite.notification.domain.repository.InAppNotificationRepository;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Base of the BC-15 integration tests (Foundations §10.5): one shared context ({@link
 * NotificationTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}), Flyway
 * schema {@code notification} on the singleton PostgreSQL container, MockMvc with the real filter
 * chain. The three scheduled processes are NOT scheduled ({@code
 * jobsite.notification.delivery.enabled=false}, {@code .digest.enabled=false}, {@code
 * .sweeper.enabled=false}): tests drive {@link DeliveryWorker#runOnce()}, {@link
 * DigestScheduler#runOnce()} and {@link DeletionSnapshotSweeper#runOnce()}; the kernel inbox and
 * outbox pollers run every 50 ms. These property names are part of the contract with the builder
 * (trace BC-15, builder contract).
 *
 * <p>State isolation. Every test starts from empty business tables ({@link #cleanSlate()}:
 * everything of the schema but the seeded templates, the inbox and the outbox) once the inbox is
 * quiet, the upstream fakes and the gateway are reset, and rows are made by this class's helpers
 * after that point. The {@code @Primary} test clock only ever moves forward: no test sets it back,
 * and every time a test asserts is read from it ({@code clock.instant()}).
 */
@SpringBootTest(
    classes = NotificationTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.notification.delivery.enabled=false",
      "jobsite.notification.digest.enabled=false",
      "jobsite.notification.sweeper.enabled=false",
      "jobsite.notification.unsubscribe.hmac-secret=it-secret-0123456789abcdef0123456789abcdef",
      "jobsite.notification.unsubscribe.base-url=https://jobsite.test"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-15")
@Timeout(value = 300, unit = TimeUnit.SECONDS)
public abstract class NotificationIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "notification";

  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId MATCHING = new ModuleId("matching");
  public static final ModuleId APPLICATION_TRACKING = new ModuleId("application-tracking");
  public static final ModuleId EMPLOYER = new ModuleId("employer");
  public static final ModuleId IDENTITY_ACCESS = new ModuleId("identity-access");

  public static final String MOBILE = "+970591234523";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  /** Business tables in delete order (children first); templates, inbox and outbox are kept. */
  private static final List<String> BUSINESS_TABLES =
      List.of(
          "digest_item",
          "delivery",
          "in_app_notification",
          "notification_preference",
          "notification_preferences",
          "pending_deletion_confirmation");

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected DeliveryWorker deliveryWorker;
  @Autowired protected DigestScheduler digestScheduler;
  @Autowired protected DeletionSnapshotSweeper sweeper;
  @Autowired protected NotificationTemplateRepository templateRepository;
  @Autowired protected NotificationPreferencesRepository preferencesRepository;
  @Autowired protected InAppNotificationRepository inAppRepository;
  @Autowired protected DeliveryRepository deliveryRepository;
  @Autowired protected DigestItemRepository digestRepository;
  @Autowired protected DeletionConfirmationRepository deletionRepository;
  @Autowired protected FakeUpstreamContactLookup contactsUpstream;
  @Autowired protected FakeUpstreamMembershipReader membershipsUpstream;
  @Autowired protected FakeUpstreamJobPostingReader jobsUpstream;

  @Autowired
  @Qualifier("notificationGatewayDelegate")
  protected ControllableGateway gateway;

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
    jdbc.sql("DELETE FROM " + SCHEMA + ".notification_template WHERE template_key LIKE 'it-%'")
        .update();
    FakeUpstreamContactLookup.reset();
    FakeUpstreamMembershipReader.reset();
    FakeUpstreamJobPostingReader.reset();
    gateway.reset();
  }

  /**
   * Waits (softly) until no inbox row is waiting for a handler. The shared {@code @Primary} test
   * clock stands still unless a test moves it, so a FAILED row is due only when its retry time is
   * not after the clock, as the inbox processor sees it.
   */
  protected void awaitQuiet() {
    try {
      await(Duration.ofSeconds(20))
          .until(() ->
              count(
                      "SELECT count(*) FROM notification.inbox WHERE status = 'RECEIVED' OR"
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

  // ------------------------------------------------------------------ ids and fixtures

  protected static JobSeekerId newSeeker() {
    return new JobSeekerId(UUID.randomUUID());
  }

  protected static JobPostingId newJob() {
    return new JobPostingId(UUID.randomUUID());
  }

  protected static EmployerId newEmployer() {
    return new EmployerId(UUID.randomUUID());
  }

  protected static UserAccountId accountOf(JobSeekerId seeker) {
    return new UserAccountId(seeker.value());
  }

  /** A seeker whose BC-01 contact is a verified email and mobile, language AR. */
  protected JobSeekerId givenSeeker() {
    JobSeekerId seeker = newSeeker();
    UserAccountId user = accountOf(seeker);
    contactsUpstream.put(
        user,
        "seeker-" + user.value().toString().substring(0, 8) + "@example.ps",
        true,
        MOBILE,
        true,
        Language.AR);
    return seeker;
  }

  protected String emailOf(UserAccountId user) {
    return contactsUpstream.findContact(user).orElseThrow().email();
  }

  /** A member of the employer known to the BC-05 fake, with a verified email (language EN). */
  protected UserAccountId givenMember(EmployerId employer, String role) {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    membershipsUpstream.add(user, employer, role);
    contactsUpstream.put(
        user,
        "member-" + user.value().toString().substring(0, 8) + "@corp.ps",
        true,
        MOBILE,
        true,
        Language.EN);
    return user;
  }

  /** An ACTIVE employer job in the BC-07 fake. */
  protected JobPostingId givenJob(EmployerId employer, String title) {
    JobPostingId job = newJob();
    jobsUpstream.put(FakeUpstreamJobPostingReader.employerJob(job, employer, title));
    return job;
  }

  // ------------------------------------------------------------------ delivery through the inbox

  protected <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return new EnvelopeFactory(new MutableClock(clock.instant()), envelopeIds).envelope(event);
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
            "SELECT status, attempts, last_error FROM notification.inbox"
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

  protected long inAppCount(UserAccountId user, String type) {
    return count(
        "SELECT count(*) FROM notification.in_app_notification WHERE recipient_id = ? AND"
            + " notification_type = ?",
        user.value(),
        type);
  }

  protected long deliveryCount(UserAccountId user, String type, String channel) {
    return count(
        "SELECT count(*) FROM notification.delivery WHERE recipient_id = ? AND notification_type ="
            + " ? AND channel = ?",
        user.value(),
        type,
        channel);
  }

  protected String deliveryStatus(UUID deliveryId) {
    return jdbc.sql("SELECT status FROM notification.delivery WHERE id = ?")
        .param(1, deliveryId)
        .query(String.class)
        .single();
  }

  protected UUID onlyDeliveryId(UserAccountId user, String type, String channel) {
    List<UUID> ids =
        jdbc.sql(
                "SELECT id FROM notification.delivery WHERE recipient_id = ? AND notification_type ="
                    + " ? AND channel = ?")
            .param(1, user.value())
            .param(2, type)
            .param(3, channel)
            .query(UUID.class)
            .list();
    assertThat(ids).as("deliveries of %s %s %s", user, type, channel).hasSize(1);
    return ids.get(0);
  }

  protected long outboxCount(String eventType, String aggregateId) {
    return count(
        "SELECT count(*) FROM notification.outbox WHERE event_type = ? AND aggregate_id = ?",
        eventType,
        aggregateId);
  }

  protected JsonNode latestOutboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM notification.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  /**
   * Installs a trigger that makes inserts into {@code notification.outbox} of the type and
   * aggregate fail; the returned runnable removes it (call it in a {@code finally}).
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION notification."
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
                + " BEFORE INSERT ON notification.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " notification."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON notification.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS notification." + fn + "()").update();
    };
  }

  /**
   * A raw {@code delivery} row (package §11 columns): PENDING, due now, attempts 0, LOOKUP,
   * template {@code seeker-welcome}, a source event of its own.
   */
  protected UUID insertPendingDelivery(UserAccountId recipient, Instant now) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO notification.delivery (id, recipient_id, notification_type, channel,"
                + " template_key, params, source_event_id, contact_source, status, attempts,"
                + " next_attempt_at, created_at, version) VALUES (?, ?, 'SEEKER_WELCOME', 'EMAIL',"
                + " 'seeker-welcome', '{}'::jsonb, ?, 'LOOKUP', 'PENDING', 0, ?, ?, 0)")
        .param(1, id)
        .param(2, recipient.value())
        .param(3, UUID.randomUUID())
        .param(4, Timestamp.from(now))
        .param(5, Timestamp.from(now))
        .update();
    return id;
  }

  protected Delivery loadDelivery(UUID id) {
    return tx.execute(s ->
        deliveryRepository
            .findById(new org.jobsite.notification.domain.model.DeliveryId(id))
            .orElseThrow());
  }

  // ------------------------------------------------------------------ REST

  protected static String stubUser(UUID id, String roles, boolean mfa) {
    return id + ";roles=" + roles + ";mfa=" + mfa;
  }

  protected static String stubUser(UserAccountId id, String roles) {
    return stubUser(id.value(), roles, false);
  }

  protected static String stubAdmin(boolean mfa) {
    return stubUser(UUID.fromString("00000000-0000-4000-a000-00000000ad15"), "ADMIN", mfa);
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
