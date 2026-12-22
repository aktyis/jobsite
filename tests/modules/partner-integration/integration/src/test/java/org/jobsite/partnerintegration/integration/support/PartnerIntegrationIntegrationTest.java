package org.jobsite.partnerintegration.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.partnerintegration.application.command.ActivateDataMappingCommand;
import org.jobsite.partnerintegration.application.command.ImportPartnerFileCommand;
import org.jobsite.partnerintegration.application.command.ImportRunSummary;
import org.jobsite.partnerintegration.application.command.RegisterPartnerCommand;
import org.jobsite.partnerintegration.application.command.SaveDataMappingCommand;
import org.jobsite.partnerintegration.application.process.ImportRunWorker;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.port.UploadedFile;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;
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
 * Base of the BC-08 integration tests (Foundations §10.5): one shared context ({@link
 * PartnerIntegrationTestApplication}, profile {@code it}, stub security with {@code X-Stub-User}),
 * Flyway per module schema on the singleton PostgreSQL container, MockMvc with the real filter
 * chain. The import scheduler runs every 24 hours, so tests drive {@link ImportRunWorker} with
 * {@code processNext()} themselves; file limits are lowered (64 KiB, 50 rows) to keep REST cases
 * small. Tests isolate themselves with fresh users, websites and job refs.
 */
@SpringBootTest(
    classes = PartnerIntegrationTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.partner.import.worker-delay=PT24H",
      "jobsite.partner.import.stuck-after=PT30M",
      "jobsite.partner.import.max-bytes=" + PartnerIntegrationIntegrationTest.MAX_BYTES,
      "jobsite.partner.import.max-rows=" + PartnerIntegrationIntegrationTest.MAX_ROWS,
      "jobsite.partner.onboarding-guide-slug=" + FakeContentQueries.SLUG
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-08")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class PartnerIntegrationIntegrationTest {

  public static final String STUB_HEADER = "X-Stub-User";
  public static final int MAX_BYTES = 65536;
  public static final int MAX_ROWS = 50;
  public static final String HEADER = "job_id,title,details,posted,deadline,type,city,link";
  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad18"));
  public static final String CONTACT_NAME = "Rami Khalil";
  public static final String CONTACT_EMAIL = "rami.khalil@contact-mail.test";
  public static final String CONTACT_PHONE = "+970599123456";

  /** A partner and its contact user. */
  public record Partner(PartnerId id, UserAccountId user, String website) {
    public Actor actor() {
      return TestActors.partner(user);
    }

    /** {@code X-Stub-User} value of the contact user. */
    public String stub() {
      return stubUser(user, "PARTNER", false);
    }
  }

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commands;
  @Autowired protected QueryBus queries;
  @Autowired protected MutableClock clock;
  @Autowired protected PartnerAdministrationApi adminApi;
  @Autowired protected PartnerDirectoryReader directory;
  @Autowired protected PartnerJobSiteRepository repository;
  @Autowired protected ImportRunWorker worker;
  @Autowired protected FakeContentQueries content;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;

  /**
   * Runs left QUEUED or RUNNING by earlier tests are closed, so {@code processNext()} always
   * reaches the current test's run and no stale run is reclaimed by surprise.
   */
  @BeforeEach
  void closeLeftoverRuns() {
    jdbc.sql(
            "UPDATE partner_integration.import_run SET status = 'FAILED', file_content = NULL,"
                + " finished_at = now() WHERE status IN ('QUEUED', 'RUNNING')")
        .update();
    content.setVisible(true);
  }

  // ------------------------------------------------------------------ ids and fixtures

  protected static String tag() {
    return UUID.randomUUID().toString().substring(0, 8);
  }

  protected static UserAccountId newUser() {
    return new UserAccountId(UUID.randomUUID());
  }

  protected static String newWebsite() {
    return "https://it-" + tag() + ".ps";
  }

  protected static String stubUser(UserAccountId id, String roles, boolean mfa) {
    return id.value() + ";roles=" + roles + ";mfa=" + mfa;
  }

  protected static String adminStub() {
    return stubUser(new UserAccountId(UUID.randomUUID()), "ADMIN", true);
  }

  /** The standard mapping of the fixture CSV ({@link #HEADER}). */
  protected static Set<FieldMapping> standardMappings() {
    return Set.of(
        new FieldMapping("job_id", StandardField.IDENTIFIER, null),
        new FieldMapping("title", StandardField.TITLE, null),
        new FieldMapping("details", StandardField.DESCRIPTION, null),
        new FieldMapping(
            "posted", StandardField.DATE_POSTED, new FieldTransform.DateFormat("dd/MM/yyyy")),
        new FieldMapping(
            "deadline", StandardField.VALID_THROUGH, new FieldTransform.DateFormat("dd/MM/yyyy")),
        new FieldMapping(
            "type",
            StandardField.EMPLOYMENT_TYPE,
            new FieldTransform.EnumLookup(
                Map.of("Full time", "FULL_TIME", "دوام كامل", "FULL_TIME", "تدريب", "INTERN"))),
        new FieldMapping("city", StandardField.JOB_LOCATION_GOVERNORATE, null),
        new FieldMapping("link", StandardField.URL, null));
  }

  /** A valid row; the URL host is the partner's own. */
  protected static String row(String ref, String title) {
    return String.join(
        ",",
        ref,
        title,
        "Details of " + title,
        "01/12/2026",
        "31/12/2026",
        "Full time",
        "Hebron",
        "https://jobs.example.ps/j/" + ref);
  }

  protected static byte[] csv(String... rows) {
    StringBuilder b = new StringBuilder(HEADER).append("\r\n");
    for (String r : rows) {
      b.append(r).append("\r\n");
    }
    return b.toString().getBytes(StandardCharsets.UTF_8);
  }

  // ------------------------------------------------------------------ seeding through the module

  protected Partner registerPartner() {
    UserAccountId user = newUser();
    String website = newWebsite();
    Result<PartnerId> r =
        commands.send(
            new RegisterPartnerCommand(
                TestActors.partner(user),
                "IT Partner " + tag(),
                URI.create(website),
                CONTACT_NAME,
                CONTACT_EMAIL,
                CONTACT_PHONE));
    return new Partner(assertSuccess(r), user, website);
  }

  protected void approve(Partner p) {
    assertSuccess(adminApi.setMoLRecommended(p.id(), ADMIN, true));
    assertSuccess(adminApi.approve(p.id(), ADMIN));
  }

  protected int activeMapping(Partner p, Set<FieldMapping> mappings) {
    int v = assertSuccess(commands.send(new SaveDataMappingCommand(p.actor(), p.id(), mappings)));
    assertSuccess(commands.send(new ActivateDataMappingCommand(p.actor(), p.id(), v)));
    return v;
  }

  /** APPROVED with {@link #standardMappings()} ACTIVE. */
  protected Partner importReady() {
    Partner p = registerPartner();
    approve(p);
    activeMapping(p, standardMappings());
    return p;
  }

  protected UUID queue(Partner p, byte[] content) {
    ImportRunSummary s =
        assertSuccess(
            commands.send(
                new ImportPartnerFileCommand(
                    p.actor(), p.id(), new UploadedFile("jobs.csv", "text/csv", content), false)));
    assertThat(s.status()).isEqualTo("QUEUED");
    return s.importRunId();
  }

  /** Calls {@code processNext()} until the run is COMPLETED or FAILED (at most 10 times). */
  protected void processUntilDone(UUID runId) {
    for (int i = 0; i < 10; i++) {
      worker.processNext();
      String s = String.valueOf(runColumn(runId, "status"));
      if (s.equals("COMPLETED") || s.equals("FAILED")) {
        return;
      }
    }
    throw new AssertionError("run " + runId + " not finished: " + runColumn(runId, "status"));
  }

  // ------------------------------------------------------------------ reads

  /** A nullable column of {@code import_run}. */
  protected Object runColumn(UUID runId, String column) {
    return jdbc.sql("SELECT " + column + " FROM partner_integration.import_run WHERE id = :id")
        .param("id", runId)
        .query()
        .optionalValue()
        .orElse(null);
  }

  protected Object partnerColumn(PartnerId id, String column) {
    return jdbc.sql(
            "SELECT " + column + " FROM partner_integration.partner_job_site WHERE id = :id")
        .param("id", id.value())
        .query()
        .optionalValue()
        .orElse(null);
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  protected long outboxCount(String eventType, PartnerId id) {
    return count(
        "SELECT count(*) FROM partner_integration.outbox WHERE event_type = ? AND aggregate_id = ?",
        eventType,
        id.value().toString());
  }

  /** Outbox payload of the #35 for one external job ref, or null. */
  protected JsonNode importedPayload(PartnerId id, String ref) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM partner_integration.outbox WHERE event_type ="
                    + " 'JobImportedFromPartner' AND aggregate_id = :a AND payload->>'externalJobRef' = :r"
                    + " ORDER BY position DESC LIMIT 1")
            .param("a", id.value().toString())
            .param("r", ref)
            .query(String.class)
            .optional()
            .orElse(null);
    return json == null ? null : objectMapper.readTree(json);
  }

  /**
   * Installs a trigger that makes every insert into {@code partner_integration.<table>} fail when
   * {@code condition} (SQL over {@code NEW}) holds, so the surrounding transaction rolls back.
   * Returns the action that drops it.
   */
  protected Runnable failInsert(String table, String condition) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION partner_integration."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF "
                + condition
                + " THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE INSERT ON partner_integration."
                + table
                + " FOR EACH ROW EXECUTE FUNCTION partner_integration."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON partner_integration." + table).update();
      jdbc.sql("DROP FUNCTION IF EXISTS partner_integration." + fn + "()").update();
    };
  }

  // ------------------------------------------------------------------ HTTP and results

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
}
