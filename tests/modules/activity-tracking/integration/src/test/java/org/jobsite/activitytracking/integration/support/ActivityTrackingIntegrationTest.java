package org.jobsite.activitytracking.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.activitytracking.infrastructure.messaging.ActivityPartitionMaintainer;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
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
 * Base of the BC-10 integration tests (Foundations §10.5): one shared context ({@link
 * ActivityTrackingTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}),
 * Flyway schema {@code activity_tracking} on the singleton PostgreSQL container, MockMvc with the
 * real filter chain. The retention scheduler is off ({@code purge-cron=-}); tests drive {@link
 * RetentionPurgeProcess} and {@link ActivityPartitionMaintainer} themselves. Properties set here
 * are part of the contract with the builder (slice plan rule 12): signal weight SAVED = 3.5, a
 * JOB_VIEWED retention override of P90D, purge batch size 2.
 *
 * <p>Upstream events are handed to the kernel transport as if relayed from the publisher's outbox
 * ({@link #deliver}); tests isolate themselves with fresh seeker, employer and posting ids.
 */
@SpringBootTest(
    classes = ActivityTrackingTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.activity.purge-cron=-",
      "jobsite.activity.purge-batch-size=2",
      "jobsite.activity.signal-weights.SAVED=3.5",
      "jobsite.activity.retention.JOB_VIEWED=P90D"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-10")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class ActivityTrackingIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "activity_tracking";

  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId JOB_DISCOVERY = new ModuleId("job-discovery");
  public static final ModuleId APPLICATION_TRACKING = new ModuleId("application-tracking");
  public static final ModuleId MATCHING = new ModuleId("matching");
  public static final ModuleId IDENTITY_ACCESS = new ModuleId("identity-access");

  public static final String CONSENT_HANDLER = "activity-tracking.BehaviorConsentChangedSubscriber";
  public static final String DELETION_HANDLER =
      "activity-tracking.AccountDeletionRequestedSubscriber";
  public static final String SAVED_HANDLER = "activity-tracking.OnJobSaved";
  public static final String VIEWED_HANDLER = "activity-tracking.OnJobViewed";
  public static final String SEARCHED_HANDLER = "activity-tracking.OnJobSearched";
  public static final String APPLIED_HANDLER = "activity-tracking.OnJobApplied";
  public static final String POOL_HANDLER = "activity-tracking.OnCandidateAddedToTalentPool";
  public static final String MATCH_HANDLER = "activity-tracking.OnMatchGenerated";
  public static final String ACTIVATED_HANDLER = "activity-tracking.OnUserAccountActivated";
  public static final String LOCKED_HANDLER = "activity-tracking.OnAccountLocked";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  @Autowired protected JdbcClient jdbc;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected RetentionPurgeProcess retention;
  @Autowired protected ActivityPartitionMaintainer maintainer;
  @Autowired protected ActivityReportReader reportReader;
  @Autowired protected PurgeRunReader purgeRunReader;

  /** Envelope ids of this test instance: sequential, distinct from every other instance. */
  private final SequentialIdGenerator envelopeIds =
      new SequentialIdGenerator(
          ThreadLocalRandom.current().nextLong(1L << 32, 1L << 56) & ~0xFFFFL);

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  // ------------------------------------------------------------------ ids and time

  protected static UUID newId() {
    return UUID.randomUUID();
  }

  protected static Instant utc(int year, int month, int day) {
    return ZonedDateTime.of(year, month, day, 10, 0, 0, 0, ZoneOffset.UTC).toInstant();
  }

  /** The 15th of the month {@code monthsAhead} months from {@code base}, 10:00 UTC. */
  protected static Instant midMonth(Instant base, int monthsAhead) {
    ZonedDateTime z = base.atZone(ZoneOffset.UTC).plusMonths(monthsAhead);
    return ZonedDateTime.of(z.getYear(), z.getMonthValue(), 15, 10, 0, 0, 0, ZoneOffset.UTC)
        .toInstant();
  }

  protected static UserAccountId account(UUID id) {
    return new UserAccountId(id);
  }

  // ------------------------------------------------------------------ delivery through the inbox

  /** An envelope of the event, {@code occurredAt} = {@code at}. */
  protected <E extends IntegrationEvent> EventEnvelope<E> envelopeAt(Instant at, E event) {
    return new EnvelopeFactory(new MutableClock(at), envelopeIds).envelope(event);
  }

  protected <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return envelopeAt(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS), event);
  }

  /** Hands an envelope to the kernel transport as if relayed from {@code source}'s outbox. */
  protected void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  /** Delivers and waits until the handler's inbox row is PROCESSED. */
  protected void deliverAndWait(ModuleId source, EventEnvelope<?> envelope, String handler) {
    deliver(source, envelope);
    await(Duration.ofSeconds(30)).until(() -> "PROCESSED".equals(inboxStatus(envelope, handler)));
  }

  protected Map<String, Object> inboxRow(EventEnvelope<?> envelope, String handler) {
    return jdbc
        .sql(
            "SELECT status, attempts, last_error FROM activity_tracking.inbox"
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

  protected long recordsOfSource(EventEnvelope<?> envelope) {
    return count(
        "SELECT count(*) FROM activity_tracking.activity_record WHERE source_event_id = ?",
        envelope.eventId());
  }

  protected Map<String, Object> recordOfSource(EventEnvelope<?> envelope) {
    return jdbc.sql("SELECT * FROM activity_tracking.activity_record WHERE source_event_id = :e")
        .param("e", envelope.eventId())
        .query()
        .singleRow();
  }

  /** An {@code Instant} from a timestamptz value as the driver returns it. */
  protected Instant instantOf(Object timestamp) {
    if (timestamp instanceof Timestamp t) {
      return t.toInstant();
    }
    return ((OffsetDateTime) timestamp).toInstant();
  }

  protected long signalsOf(UUID seeker) {
    return count(
        "SELECT count(*) FROM activity_tracking.outbox WHERE event_type = 'BehaviorSignalRecorded'"
            + " AND aggregate_id = ?",
        seeker.toString());
  }

  protected JsonNode latestOutboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM activity_tracking.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  /** The partition (relation name) that stores the row with this record id. */
  protected String partitionOf(UUID recordId) {
    return jdbc.sql(
            "SELECT c.relname FROM activity_tracking.activity_record a"
                + " JOIN pg_class c ON c.oid = a.tableoid WHERE a.id = :id")
        .param("id", recordId)
        .query(String.class)
        .single();
  }

  /**
   * Inserts one activity_record row with the package §11 columns only (every other column has a
   * default); {@code detailsJson} is a JSON object.
   */
  protected UUID insertRecord(
      String activityType, String actorType, UUID actorId, Instant occurredAt, String detailsJson) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO activity_tracking.activity_record (id, actor_type, actor_id,"
                + " activity_type, details, occurred_at, source_event_id, recorded_at)"
                + " VALUES (:id, :at, :actor, :type, CAST(:details AS jsonb), :occ, :src, :rec)")
        .param("id", id)
        .param("at", actorType)
        .param("actor", actorId)
        .param("type", activityType)
        .param("details", detailsJson)
        .param("occ", Timestamp.from(occurredAt))
        .param("src", UUID.randomUUID())
        .param("rec", Timestamp.from(occurredAt))
        .update();
    return id;
  }

  protected UUID insertRecord(String activityType, Instant occurredAt) {
    return insertRecord(activityType, "SYSTEM", null, occurredAt, "{}");
  }

  protected void deleteAllRecords() {
    jdbc.sql("DELETE FROM activity_tracking.activity_record").update();
  }

  /**
   * Installs a trigger that makes every insert into {@code activity_tracking.outbox} of {@code
   * eventType} for {@code aggregateId} fail, so the surrounding transaction rolls back. Returns the
   * cleanup.
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION activity_tracking."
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
                + " BEFORE INSERT ON activity_tracking.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " activity_tracking."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON activity_tracking.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS activity_tracking." + fn + "()").update();
    };
  }

  // ------------------------------------------------------------------ REST

  protected static String stubUser(UUID id, String roles, boolean mfa) {
    return id + ";roles=" + roles + ";mfa=" + mfa;
  }

  protected static String admin() {
    return stubUser(UUID.randomUUID(), "ADMIN", true);
  }

  protected static String seekerUser() {
    return stubUser(UUID.randomUUID(), "JOB_SEEKER", false);
  }

  protected static String employerUser() {
    return stubUser(UUID.randomUUID(), "EMPLOYER_OWNER", false);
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
