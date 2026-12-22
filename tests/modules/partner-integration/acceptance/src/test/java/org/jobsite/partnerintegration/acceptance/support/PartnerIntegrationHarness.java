package org.jobsite.partnerintegration.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.describe;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.partnerintegration.application.PartnerIntegrationApplicationModule;
import org.jobsite.partnerintegration.application.PartnerIntegrationDependencies;
import org.jobsite.partnerintegration.application.PartnerIntegrationSettings;
import org.jobsite.partnerintegration.application.command.ActivateDataMappingCommand;
import org.jobsite.partnerintegration.application.command.ImportPartnerFileCommand;
import org.jobsite.partnerintegration.application.command.ImportRunSummary;
import org.jobsite.partnerintegration.application.command.RegisterPartnerCommand;
import org.jobsite.partnerintegration.application.command.SaveDataMappingCommand;
import org.jobsite.partnerintegration.application.process.ImportRunWorker;
import org.jobsite.partnerintegration.application.query.DataMappingVersionView;
import org.jobsite.partnerintegration.application.query.GetDataMappingsQuery;
import org.jobsite.partnerintegration.application.query.GetImportRunQuery;
import org.jobsite.partnerintegration.application.query.GetPartnerQuery;
import org.jobsite.partnerintegration.application.query.ImportRunView;
import org.jobsite.partnerintegration.application.query.PartnerDetailsView;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.port.UploadedFile;

/**
 * BC-08 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * PartnerIntegrationApplicationModule.handlers(new PartnerIntegrationDependencies(...))} on an
 * {@link InMemoryBus}, repositories and the three domain ports replaced by the fakes of this
 * package, {@link MutableClock}, {@link SequentialIdGenerator}, a module-bound {@link
 * RecordingEventPublisher}. The {@code contracts.api} implementations are the module's facades over
 * the same bus (K-47 provider rule, plan rule 5); BC-14 is replaced by calling them directly. The
 * {@link ImportRunWorker} is driven by {@code processNext()} (no scheduler).
 *
 * <p>Seed helpers use public commands, queries and facades only; no domain object is built by a
 * test except the value objects a command carries ({@link FieldMapping}, {@link UploadedFile}).
 *
 * <p>CSV fixture: {@link #HEADER} columns mapped by {@link #standardMappings()}; the column {@code
 * partner_notes} is deliberately unmapped (INV-BC08-10). The partner website {@link #WEBSITE} gives
 * the source name {@link #SOURCE_NAME} (US-51 AC1).
 */
public final class PartnerIntegrationHarness {

  public static final Instant T0 = Instant.parse("2026-12-22T09:00:00Z");
  public static final ModuleId MODULE = new ModuleId("partner-integration");

  /** The acting administrator passed by BC-14 (G-XQ-12). */
  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad08"));

  /** An ADMIN caller of the partner endpoints (MFA verified). */
  public static final Actor ADMIN_ACTOR = TestActors.admin(true);

  public static final String WEBSITE = "https://www.samplejobsite.ps/jobs";
  public static final String SOURCE_NAME = "samplejobsite.ps";
  public static final String ORGANIZATION = "Sample Job Site Ltd";
  public static final String CONTACT_NAME = "Rami Khalil";
  public static final String CONTACT_EMAIL = "rami.khalil@contact-mail.test";
  public static final String CONTACT_PHONE = "+970599123456";

  public static final String HEADER =
      "job_id,title,details,posted,deadline,type,city,link,partner_notes";
  public static final String PARTNER_NOTE = "PARTNER-ONLY-NOTE";
  public static final String GOVERNORATE = "Hebron";

  public static final Map<String, String> EMPLOYMENT_TYPES =
      Map.of("Full time", "FULL_TIME", "دوام كامل", "FULL_TIME", "تدريب", "INTERN");

  /** A registered partner and its contact user (G-XQ-13). */
  public record Partner(PartnerId id, UserAccountId user) {
    public Actor actor() {
      return TestActors.partner(user);
    }
  }

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryPartnerJobSiteRepository partners = new InMemoryPartnerJobSiteRepository();
  public final InMemoryExternalJobReferenceRepository refs =
      new InMemoryExternalJobReferenceRepository();
  public final InMemoryImportRunRepository runs = new InMemoryImportRunRepository();
  public final FakeJobSchemaCompliancePort compliance = new FakeJobSchemaCompliancePort();
  public final FakeOnboardingGuideLink guide = new FakeOnboardingGuideLink();
  public final SimpleCsvFeed feed = new SimpleCsvFeed();

  public final PartnerIntegrationSettings settings;
  public final PartnerIntegrationDependencies deps;
  public final InMemoryBus bus;
  public final PartnerAdministrationApi admin;
  public final PartnerDirectoryReader directory;
  public final ImportRunWorker worker;

  private final AtomicLong users = new AtomicLong(0xC0001L);

  public PartnerIntegrationHarness() {
    this(PartnerIntegrationSettings.defaults());
  }

  /** The module with other settings (small file limits, T-BC08 intake cases). */
  public PartnerIntegrationHarness(PartnerIntegrationSettings settings) {
    this.settings = settings;
    deps =
        new PartnerIntegrationDependencies(
            partners, refs, runs, compliance, guide, feed, settings, clock, ids, events);
    bus = InMemoryBus.of(PartnerIntegrationApplicationModule.handlers(deps));
    admin = PartnerIntegrationApplicationModule.administrationApi(bus);
    directory = PartnerIntegrationApplicationModule.directoryReader(bus);
    worker = PartnerIntegrationApplicationModule.importRunWorker(deps, bus, bus);
  }

  // ------------------------------------------------------------------ registration, admin

  public UserAccountId newUser() {
    return new UserAccountId(
        new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | users.getAndIncrement()));
  }

  public static RegisterPartnerCommand registration(UserAccountId user, String website) {
    return new RegisterPartnerCommand(
        TestActors.partner(user),
        ORGANIZATION,
        URI.create(website),
        CONTACT_NAME,
        CONTACT_EMAIL,
        CONTACT_PHONE);
  }

  public Result<PartnerId> register(RegisterPartnerCommand command) {
    return bus.send(command);
  }

  public Partner givenRegistered(String website) {
    UserAccountId user = newUser();
    Result<PartnerId> r = register(registration(user, website));
    assertThat(r.isSuccess()).as("seed: register %s -> %s", website, describe(r)).isTrue();
    return new Partner(r.value(), user);
  }

  /** REGISTERED -> MoL flag -> APPROVED through the admin facade (BC-14 stand-in). */
  public Partner givenApproved(String website) {
    Partner p = givenRegistered(website);
    approve(p);
    return p;
  }

  public void approve(Partner p) {
    Result<Void> mol = admin.setMoLRecommended(p.id(), ADMIN, true);
    assertThat(mol.isSuccess()).as("seed: MoL flag -> %s", describe(mol)).isTrue();
    Result<Void> a = admin.approve(p.id(), ADMIN);
    assertThat(a.isSuccess()).as("seed: approve -> %s", describe(a)).isTrue();
  }

  /** APPROVED partner on {@link #WEBSITE} with {@link #standardMappings()} ACTIVE as version 1. */
  public Partner givenImportReady() {
    return givenImportReady(WEBSITE);
  }

  public Partner givenImportReady(String website) {
    Partner p = givenApproved(website);
    givenActiveMapping(p, standardMappings());
    return p;
  }

  // ------------------------------------------------------------------ data mappings

  /** Every required partner field of the fixture CSV, with the three transform kinds in use. */
  public static Set<FieldMapping> standardMappings() {
    return Set.of(
        new FieldMapping("job_id", StandardField.IDENTIFIER, null),
        new FieldMapping("title", StandardField.TITLE, null),
        new FieldMapping("details", StandardField.DESCRIPTION, null),
        new FieldMapping(
            "posted", StandardField.DATE_POSTED, new FieldTransform.DateFormat("dd/MM/yyyy")),
        new FieldMapping(
            "deadline", StandardField.VALID_THROUGH, new FieldTransform.DateFormat("dd/MM/yyyy")),
        new FieldMapping(
            "type", StandardField.EMPLOYMENT_TYPE, new FieldTransform.EnumLookup(EMPLOYMENT_TYPES)),
        new FieldMapping("city", StandardField.JOB_LOCATION_GOVERNORATE, null),
        new FieldMapping("link", StandardField.URL, null));
  }

  /** {@code base} without the mappings of the given standard fields. */
  public static Set<FieldMapping> without(Set<FieldMapping> base, StandardField... fields) {
    Set<StandardField> drop = Set.of(fields);
    return Set.copyOf(base.stream().filter(m -> !drop.contains(m.standardField())).toList());
  }

  public Result<Integer> saveDraft(Partner p, Actor actor, Set<FieldMapping> mappings) {
    return bus.send(new SaveDataMappingCommand(actor, p.id(), mappings));
  }

  public Result<Void> activate(Partner p, Actor actor, int version) {
    return bus.send(new ActivateDataMappingCommand(actor, p.id(), version));
  }

  public int givenActiveMapping(Partner p, Set<FieldMapping> mappings) {
    Result<Integer> saved = saveDraft(p, p.actor(), mappings);
    assertThat(saved.isSuccess()).as("seed: save draft -> %s", describe(saved)).isTrue();
    Result<Void> a = activate(p, p.actor(), saved.value());
    assertThat(a.isSuccess()).as("seed: activate -> %s", describe(a)).isTrue();
    return saved.value();
  }

  public List<DataMappingVersionView> mappings(PartnerId id) {
    Result<List<DataMappingVersionView>> r = bus.ask(new GetDataMappingsQuery(ADMIN_ACTOR, id));
    assertThat(r.isSuccess()).as("read: mappings -> %s", describe(r)).isTrue();
    return r.value();
  }

  public PartnerDetailsView details(PartnerId id) {
    Result<PartnerDetailsView> r = bus.ask(new GetPartnerQuery(ADMIN_ACTOR, id));
    assertThat(r.isSuccess()).as("read: partner -> %s", describe(r)).isTrue();
    return r.value();
  }

  // ------------------------------------------------------------------ CSV and imports

  /** A valid fixture row: posted 01/12/2026, deadline 31/12/2026, "Full time", link per id. */
  public static String row(String id, String title) {
    return row(id, title, "31/12/2026", "Full time", link(id));
  }

  public static String row(String id, String title, String deadline, String type, String link) {
    return String.join(
        ",",
        id,
        title,
        "Details of " + title,
        "01/12/2026",
        deadline,
        type,
        GOVERNORATE,
        link,
        PARTNER_NOTE + "-" + id);
  }

  public static String link(String id) {
    return "https://samplejobsite.ps/j/" + id;
  }

  /** {@link #HEADER} + rows, CRLF line ends, UTF-8. */
  public static byte[] csv(String... rows) {
    return csvWithHeader(HEADER, rows);
  }

  public static byte[] csvWithHeader(String header, String... rows) {
    StringBuilder b = new StringBuilder(header).append("\r\n");
    for (String r : rows) {
      b.append(r).append("\r\n");
    }
    return b.toString().getBytes(StandardCharsets.UTF_8);
  }

  public static UploadedFile file(byte[] content) {
    return new UploadedFile("jobs.csv", "text/csv", content);
  }

  public Result<ImportRunSummary> startImport(
      Partner p, Actor actor, byte[] content, boolean ignoreUnchangedHash) {
    return bus.send(
        new ImportPartnerFileCommand(actor, p.id(), file(content), ignoreUnchangedHash));
  }

  public ImportRunSummary givenQueued(Partner p, Actor actor, byte[] content, boolean ignore) {
    Result<ImportRunSummary> r = startImport(p, actor, content, ignore);
    assertThat(r.isSuccess()).as("seed: import -> %s", describe(r)).isTrue();
    return r.value();
  }

  /** Queues the file as the partner user and lets the worker process it. */
  public ImportRunView importAndProcess(Partner p, byte[] content) {
    ImportRunSummary s = givenQueued(p, p.actor(), content, false);
    worker.processNext();
    return run(p, s.importRunId());
  }

  public Result<ImportRunView> askRun(Partner p, Actor actor, UUID runId) {
    return bus.ask(new GetImportRunQuery(actor, p.id(), runId));
  }

  public ImportRunView run(Partner p, UUID runId) {
    Result<ImportRunView> r = askRun(p, ADMIN_ACTOR, runId);
    assertThat(r.isSuccess()).as("read: run -> %s", describe(r)).isTrue();
    return r.value();
  }

  // ------------------------------------------------------------------ events

  /** #35 of one partner, in publish order. */
  public List<JobImportedFromPartner> imported(PartnerId id) {
    return events.eventsOfType(JobImportedFromPartner.class).stream()
        .filter(e -> e.partnerId().equals(id))
        .toList();
  }

  public List<String> importedRefs(PartnerId id) {
    return imported(id).stream().map(JobImportedFromPartner::externalJobRef).toList();
  }

  /** All recorded events of one partner (aggregateId = partnerId), in order. */
  public List<IntegrationEvent> eventsFor(PartnerId id) {
    return events.events().stream()
        .filter(e -> e.aggregateId().equals(id.value().toString()))
        .toList();
  }
}
