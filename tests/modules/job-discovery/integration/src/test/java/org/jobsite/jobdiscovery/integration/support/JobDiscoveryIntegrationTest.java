package org.jobsite.jobdiscovery.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.jobdiscovery.integration.support.FakeUpstreamJobPostingReader.Builder;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Base of the BC-12 integration tests (Foundations §10.5): one shared context ({@link
 * JobDiscoveryTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}), Flyway
 * schema {@code job_discovery} on the singleton PostgreSQL container, the real OpenSearch container
 * behind the real adapters (the two sync-call budgets are PT1S for the whole shared context: the
 * prompt fakes answer at once, only a latch makes them exceed it), MockMvc with the real filter
 * chain. The index reconciler is off, the kernel inbox and outbox pollers run every 50 ms. These
 * property names are part of the contract with the builder (trace BC-12, TS-15).
 *
 * <p>Isolation: every test starts from empty business tables and empty indices (documents deleted
 * through the HTTP API with {@code refresh=true}; the index and its alias are never dropped, they
 * are created by the module's own initializer) and reset upstream fakes. OpenSearch is near-real
 * time: after a write the tests call {@link #refreshIndices()} or poll with Awaitility.
 */
@SpringBootTest(
    classes = JobDiscoveryTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.job-discovery.index-reconciler.enabled=false",
      "jobsite.job-discovery.opensearch.init-fatal=false",
      "jobsite.job-discovery.matching.timeout=PT1S",
      "jobsite.job-discovery.query-understanding.timeout=PT1S"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-12")
@Timeout(value = 300, unit = TimeUnit.SECONDS)
public abstract class JobDiscoveryIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "job_discovery";
  public static final String API = "/api/v1";

  public static final ModuleId JOB_POSTING = new ModuleId("job-posting");
  public static final ModuleId EMPLOYER = new ModuleId("employer");
  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId TAXONOMY = new ModuleId("taxonomy");

  public static final String ON_JOB_PUBLISHED = "job-discovery.OnJobPublished";
  public static final String ON_JOB_UPDATED = "job-discovery.OnJobUpdated";
  public static final String ON_JOB_SUSPENDED = "job-discovery.OnJobSuspended";
  public static final String ON_VERIFIED = "job-discovery.OnEmployerVerified";
  public static final String ON_REVOKED = "job-discovery.OnEmployerVerificationRevoked";
  public static final String ON_DELETION = "job-discovery.OnAccountDeletionRequested";
  public static final String ON_DEACTIVATED = "job-discovery.OnJobSeekerDeactivated";

  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());
  private static final HttpClient HTTP = HttpClient.newHttpClient();

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MessageTransport transport;
  @Autowired protected MutableClock clock;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected TransactionTemplate tx;
  @Autowired protected FakeUpstreamJobPostingReader postings;
  @Autowired protected FakeUpstreamEmployerPublicProfileReader employers;
  @Autowired protected FakeUpstreamRankedResultsReader matching;
  @Autowired protected FakeUpstreamQueryUnderstanding understanding;
  @Autowired protected FakeUpstreamTaxonomyReader taxonomy;
  @Autowired protected FakeUpstreamContentQueries content;

  @org.springframework.beans.factory.annotation.Value("${jobsite.opensearch.url}")
  protected String openSearchUrl;

  private final SequentialIdGenerator envelopeIds =
      new SequentialIdGenerator(
          ThreadLocalRandom.current().nextLong(1L << 32, 1L << 56) & ~0xFFFFL);

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(50));
  }

  // ------------------------------------------------------------------ isolation

  @BeforeEach
  void cleanSlate() throws Exception {
    clock.set(Instant.now().truncatedTo(ChronoUnit.MILLIS));
    awaitIndicesExist();
    awaitQuiet();
    for (String table :
        List.of(
            "saved_search_match",
            "saved_search",
            "saved_job",
            "interested_list",
            "seeker_alert_state",
            "purged_seeker")) {
      jdbc.sql("DELETE FROM " + SCHEMA + "." + table).update();
    }
    for (String index : List.of("job_listings", "saved_search_queries")) {
      openSearch(
          "POST",
          "/" + index + "/_delete_by_query?refresh=true&conflicts=proceed",
          "{\"query\":{\"match_all\":{}}}");
    }
    postings.reset();
    employers.reset();
    matching.reset();
    understanding.reset();
    taxonomy.reset();
    content.reset();
  }

  /** The module's initializer creates the aliases after startup (non-fatal, lazy). */
  protected void awaitIndicesExist() {
    await(Duration.ofSeconds(60))
        .until(() ->
            status("HEAD", "/job_listings") == 200
                && status("HEAD", "/saved_search_queries") == 200);
  }

  /**
   * Waits (softly) until no inbox row is waiting for a handler. The shared {@code @Primary} test
   * clock stands still after {@link #cleanSlate()}, so a FAILED row is due only when its retry time
   * is not after the clock; a test that wants to see a retry advances the clock itself.
   */
  protected void awaitQuiet() {
    try {
      await(Duration.ofSeconds(20))
          .until(() ->
              count(
                      "SELECT count(*) FROM job_discovery.inbox WHERE status = 'RECEIVED' OR"
                          + " (status = 'FAILED' AND next_attempt_at <= ?)",
                      java.sql.Timestamp.from(clock.instant()))
                  == 0);
    } catch (org.awaitility.core.ConditionTimeoutException ignored) {
      // a leftover row of an earlier test must not fail this one
    }
  }

  // ------------------------------------------------------------------ OpenSearch over plain HTTP

  protected JsonNode openSearch(String method, String path, String json) throws Exception {
    HttpRequest.Builder b =
        HttpRequest.newBuilder(URI.create(openSearchUrl + path))
            .header("Content-Type", "application/json");
    b.method(
        method,
        json == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(json));
    HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    return r.body().isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(r.body());
  }

  protected int status(String method, String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(openSearchUrl + path))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
    return HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
  }

  protected void refreshIndices() throws Exception {
    openSearch("POST", "/job_listings/_refresh", null);
    openSearch("POST", "/saved_search_queries/_refresh", null);
  }

  /** Number of documents of an alias matching a query body. */
  protected long osCount(String index, String queryJson) throws Exception {
    refreshIndices();
    return openSearch("POST", "/" + index + "/_count", "{\"query\":" + queryJson + "}")
        .path("count")
        .asLong();
  }

  /** The stored {@code _source} of a document of an alias, or a missing node. */
  protected JsonNode osDocument(String index, String id) throws Exception {
    refreshIndices();
    return openSearch("GET", "/" + index + "/_doc/" + id, null).path("_source");
  }

  // ------------------------------------------------------------------ ids, actors, stubs

  protected static JobSeekerId newSeeker() {
    return new JobSeekerId(UUID.randomUUID());
  }

  protected static JobPostingId newJob() {
    return new JobPostingId(UUID.randomUUID());
  }

  protected static EmployerId newEmployer() {
    return new EmployerId(UUID.randomUUID());
  }

  protected static String seekerStub(JobSeekerId seeker) {
    return seeker.value() + ";roles=JOB_SEEKER;mfa=false";
  }

  protected static String employerStub() {
    return UUID.randomUUID() + ";roles=EMPLOYER_OWNER;mfa=false";
  }

  protected MockHttpServletResponse call(MockHttpServletRequestBuilder request, String stub)
      throws Exception {
    if (stub != null) {
      request = request.header(STUB_HEADER, stub);
    }
    return mvc.perform(request).andReturn().getResponse();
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

  protected static <T> T assertSuccess(Result<T> result) {
    assertThat(result.isSuccess())
        .as(result.isSuccess() ? "" : result.error().code() + ": " + result.error().message())
        .isTrue();
    return result.value();
  }

  // ------------------------------------------------------------------ delivery through the inbox

  /** An envelope whose {@code occurredAt} is {@code at}. */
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

  protected Map<String, Object> inboxRow(EventEnvelope<?> envelope, String handler) {
    return jdbc
        .sql(
            "SELECT status, attempts, last_error FROM job_discovery.inbox"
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

  protected Builder posting(JobPostingId id) {
    return new Builder(id);
  }

  /**
   * The reader answers for the posting, then #22 goes through the inbox; the index is refreshed.
   */
  protected JobPostingId publish(Builder posting) throws Exception {
    var view = posting.build();
    postings.put(view);
    if (view.employerId() != null && employers.findPublicProfile(view.employerId()).isEmpty()) {
      employers.put(view.employerId(), "Employer", null, null, false);
    }
    deliverAndWait(
        JOB_POSTING,
        envelope(
            new JobPublished(
                view.jobPostingId(),
                view.employerId(),
                "PARTNER".equals(view.sourceType())
                    ? PostingSourceType.PARTNER
                    : PostingSourceType.EMPLOYER,
                view.publishedAt(),
                view.deadline())),
        ON_JOB_PUBLISHED);
    refreshIndices();
    return view.jobPostingId();
  }

  protected void employer(
      EmployerId id, String name, DocumentId logo, String industry, boolean badge) {
    employers.put(id, name, logo, industry, badge);
  }

  protected static LocalDate in(int days) {
    return LocalDate.now().plusDays(days);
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
        "SELECT count(*) FROM job_discovery.outbox WHERE event_type = ? AND aggregate_id = ?",
        eventType,
        aggregateId);
  }

  protected long outboxCount(String eventType) {
    return count("SELECT count(*) FROM job_discovery.outbox WHERE event_type = ?", eventType);
  }

  protected JsonNode latestOutboxPayload(String eventType, String aggregateId) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM job_discovery.outbox WHERE event_type = :t"
                    + " AND aggregate_id = :a ORDER BY position DESC LIMIT 1")
            .param("t", eventType)
            .param("a", aggregateId)
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  /**
   * Installs a trigger that makes inserts into {@code job_discovery.outbox} of the type (and, when
   * given, the aggregate) fail. Returns the undo.
   */
  protected Runnable failOutboxInsert(String eventType, String aggregateId) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    String aggregate = aggregateId == null ? "" : " AND NEW.aggregate_id = '" + aggregateId + "'";
    jdbc.sql(
            "CREATE FUNCTION job_discovery."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.event_type = '"
                + eventType
                + "'"
                + aggregate
                + " THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE INSERT ON job_discovery.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " job_discovery."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON job_discovery.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS job_discovery." + fn + "()").update();
    };
  }
}
