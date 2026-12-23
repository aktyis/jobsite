package org.jobsite.backoffice.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.describe;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.backoffice.application.BackOfficeApplicationModule;
import org.jobsite.backoffice.application.BackOfficeDependencies;
import org.jobsite.backoffice.application.process.AdminFollowUpRetrier;
import org.jobsite.backoffice.application.process.VerificationQueueAgeMonitor;
import org.jobsite.backoffice.contracts.events.ModerationActionRecorded;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.SettingConstraints;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.backoffice.domain.model.SettingValueType;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;

/**
 * BC-14 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * BackOfficeApplicationModule.handlers(new BackOfficeDependencies(...))} on an {@link InMemoryBus},
 * repositories and the ten owner ports replaced by the fakes of this package, {@link MutableClock},
 * {@link SequentialIdGenerator} and a module-bound {@link RecordingEventPublisher}. The follow-up
 * retrier and the queue-age monitor are driven synchronously (no scheduler). Incoming events go
 * through {@link EnvelopeFactory} and {@link #deliver}, which emulates the inbox transaction: every
 * in-memory store is snapshotted first and restored when the handler fails or throws.
 *
 * <p>One harness per test (create it in {@code @BeforeEach}); nothing is static. Every time a test
 * asserts is read from {@link #clock}; an event that must carry another time gets an envelope built
 * with {@link #envelopeAt}.
 */
public final class BackOfficeHarness {

  /** A Wednesday morning, UTC. */
  public static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");

  public static final ModuleId MODULE = new ModuleId("back-office");

  public static final String ON_VERIFICATION_FAILED = "back-office.OnEmployerVerificationFailed";
  public static final String ON_VERIFIED = "back-office.OnEmployerVerified";
  public static final String ON_WEIGHTS_CHANGED = "back-office.OnMatchingWeightsChanged";
  public static final String ON_PARTNER_ONBOARDED = "back-office.OnPartnerOnboarded";

  public static final Duration RETRY_INTERVAL = Duration.ofMinutes(5);
  public static final Duration GIVE_UP_AFTER = Duration.ofHours(24);
  public static final int FOLLOW_UP_BATCH = 50;
  public static final int SLA_WORKING_DAYS = 5;

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);
  public final CallLog calls = new CallLog();

  public final InMemoryAdminAuditEntryRepository audit = new InMemoryAdminAuditEntryRepository();
  public final InMemorySystemSettingRepository settings = new InMemorySystemSettingRepository();
  public final InMemoryModerationCaseRepository cases = new InMemoryModerationCaseRepository();
  public final InMemoryVerificationQueueRepository queue =
      new InMemoryVerificationQueueRepository();
  public final InMemoryOnboardedPartnerRepository partners =
      new InMemoryOnboardedPartnerRepository();
  public final InMemoryAdminFollowUpRepository followUps = new InMemoryAdminFollowUpRepository();

  public final FakeJobSeekerAdminPort jobSeekers = new FakeJobSeekerAdminPort(calls);
  public final FakeEmployerAdminPort employers = new FakeEmployerAdminPort(calls);
  public final FakeVerificationOfficerPort verification = new FakeVerificationOfficerPort(calls);
  public final FakeJobPostingModerationPort jobPostings = new FakeJobPostingModerationPort(calls);
  public final FakeJobPostingStatisticsPort postingStatistics =
      new FakeJobPostingStatisticsPort(calls);
  public final FakeMatchingPolicyPort matchingPolicy = new FakeMatchingPolicyPort(calls);
  public final FakeTaxonomyAdministrationPort taxonomy = new FakeTaxonomyAdministrationPort(calls);
  public final FakeIdentityAdminPort identity = new FakeIdentityAdminPort(calls);
  public final FakePartnerAdministrationPort partnersAdmin =
      new FakePartnerAdministrationPort(calls);
  public final FakeActivityReportPort activityReports = new FakeActivityReportPort(calls);
  public final FakeAdminActionLock locks = new FakeAdminActionLock(calls);

  public final RecordingVerificationQueueMetrics metrics = new RecordingVerificationQueueMetrics();

  public final BackOfficeDependencies deps;
  public final InMemoryBus bus;
  public final AdminFollowUpRetrier retrier;
  public final VerificationQueueAgeMonitor monitor;

  /** Envelopes of incoming events, event ids far from the module's own id sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  /** An ADMIN with MFA. */
  public final Actor admin = TestActors.admin(new UserAccountId(uuid(0xAD01)), true);

  /** A VERIFICATION_OFFICER with MFA (another account than {@link #admin}). */
  public final Actor officer =
      TestActors.user(new UserAccountId(uuid(0x0FF1)), true, Role.VERIFICATION_OFFICER);

  /** A MATCHING_POLICY_OWNER with MFA that is not an ADMIN. */
  public final Actor policyOwner =
      TestActors.user(new UserAccountId(uuid(0x0B01)), true, Role.MATCHING_POLICY_OWNER);

  private final AtomicLong seq = new AtomicLong(0xB0001L);
  private final AtomicLong envelopeBase = new AtomicLong(0x20000);

  public BackOfficeHarness() {
    deps =
        new BackOfficeDependencies(
            audit,
            settings,
            cases,
            queue,
            partners,
            jobSeekers,
            employers,
            verification,
            jobPostings,
            postingStatistics,
            matchingPolicy,
            taxonomy,
            identity,
            partnersAdmin,
            activityReports,
            clock,
            ids,
            events,
            followUps,
            locks);
    bus = InMemoryBus.of(BackOfficeApplicationModule.handlers(deps));
    retrier =
        BackOfficeApplicationModule.followUpRetrier(
            deps, bus, RETRY_INTERVAL, GIVE_UP_AFTER, FOLLOW_UP_BATCH);
    monitor =
        BackOfficeApplicationModule.verificationQueueAgeMonitor(deps, metrics, SLA_WORKING_DAYS);
  }

  private static UUID uuid(long low) {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | low);
  }

  // ------------------------------------------------------------------ transaction emulation

  private List<Snapshottable> stores() {
    return List.of(audit, cases, queue, partners, followUps);
  }

  /**
   * Runs the named subscriber like one inbox row: a {@code Failure} or an exception rolls the
   * in-memory stores back (the exception is rethrown).
   */
  public Result<Void> deliver(String handler, EventEnvelope<?> envelope) {
    List<Object> images = stores().stream().map(Snapshottable::snapshot).toList();
    boolean ok = false;
    try {
      Result<Void> result = bus.deliver(handler, envelope);
      ok = result.isSuccess();
      return result;
    } finally {
      if (!ok) {
        for (int i = 0; i < images.size(); i++) {
          stores().get(i).restore(images.get(i));
        }
      }
    }
  }

  public void deliverOk(String handler, EventEnvelope<?> envelope) {
    Result<Void> r = deliver(handler, envelope);
    assertThat(r.isSuccess()).as("seed: %s -> %s", handler, describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ identities

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

  public EmployerId newEmployer() {
    return new EmployerId(nextUuid());
  }

  public JobSeekerId newSeeker() {
    return new JobSeekerId(nextUuid());
  }

  public JobPostingId newJob() {
    return new JobPostingId(nextUuid());
  }

  public UserAccountId newUser() {
    return new UserAccountId(nextUuid());
  }

  public PartnerId newPartner() {
    return new PartnerId(nextUuid());
  }

  public DocumentId newDocument() {
    return new DocumentId(nextUuid());
  }

  /** The admin id an audit entry carries for the actor (G-XQ-12). */
  public static AdminId adminOf(Actor actor) {
    return AdminId.forUserAccount(actor.userAccountId());
  }

  // ------------------------------------------------------------------ seeding

  /** A system setting with an INTEGER or DECIMAL range, both descriptions filled. */
  public SystemSetting setting(
      String key, SettingValueType type, String value, String min, String max) {
    SettingConstraints constraints =
        new SettingConstraints(
            min == null ? null : new BigDecimal(min),
            max == null ? null : new BigDecimal(max),
            null);
    SystemSetting s =
        SystemSetting.define(
            assertSuccess(SettingKey.of(key)),
            type,
            value,
            constraints,
            new LocalizedText("AR text of " + key, "EN text of " + key),
            clock.instant());
    settings.save(s);
    return s;
  }

  public SettingKey key(String key) {
    return assertSuccess(SettingKey.of(key));
  }

  // ------------------------------------------------------------------ events of other modules

  /** An envelope whose occurredAt is {@code at} (a fresh event id). */
  public <E extends IntegrationEvent> EventEnvelope<E> envelopeAt(Instant at, E event) {
    return new EnvelopeFactory(
            new MutableClock(at), new SequentialIdGenerator(envelopeBase.getAndAdd(16)))
        .envelope(event);
  }

  /** #21b for the employer, occurred at {@code at}, delivered through the real handler. */
  public Result<Void> verificationFailed(EmployerId employer, String reason, Instant at) {
    return deliver(
        ON_VERIFICATION_FAILED, envelopeAt(at, new EmployerVerificationFailed(employer, reason)));
  }

  /** The employer waits in the queue (seeded through #21b). */
  public void enqueue(EmployerId employer, Instant at) {
    assertThat(verificationFailed(employer, "auto-check failed", at).isSuccess())
        .as("seed: #21b")
        .isTrue();
    assertThat(queue.contains(employer)).as("seed: %s is queued", employer).isTrue();
  }

  public Result<Void> verified(EmployerId employer) {
    return deliver(
        ON_VERIFIED, envelopes.envelope(new EmployerVerified(employer, "MANUAL", clock.instant())));
  }

  public Result<Void> weightsChanged(int version, AdminId changedBy, String reason) {
    return deliver(ON_WEIGHTS_CHANGED, weightsEnvelope(version, changedBy, reason));
  }

  public EventEnvelope<MatchingWeightsChanged> weightsEnvelope(
      int version, AdminId changedBy, String reason) {
    return envelopes.envelope(
        new MatchingWeightsChanged(
            version,
            60,
            changedBy,
            java.util.Map.of("SKILLS", new BigDecimal("0.30")),
            reason,
            null));
  }

  public Result<Void> partnerOnboarded(PartnerId partner, String organizationName, Instant at) {
    return deliver(
        ON_PARTNER_ONBOARDED, envelopeAt(at, new PartnerOnboarded(partner, organizationName)));
  }

  // ------------------------------------------------------------------ commands and reads

  /**
   * Sends the command and expects a Success of the whole command (an owner rejection is a Success).
   */
  public <R> R send(Command<R> command) {
    return assertSuccess(bus.send(command));
  }

  public <R> List<R> published(Class<R> type) {
    return events.events().stream().filter(type::isInstance).map(type::cast).toList();
  }

  public List<ModerationActionRecorded> recorded() {
    return events.eventsOfType(ModerationActionRecorded.class);
  }

  /** The #38 published for the entry; asserts there is exactly one. */
  public ModerationActionRecorded recordedFor(AdminAuditEntry entry) {
    List<ModerationActionRecorded> hits =
        recorded().stream().filter(e -> e.auditEntryId().equals(entry.id().value())).toList();
    assertThat(hits).as("#38 for audit entry %s", entry.id()).hasSize(1);
    return hits.get(0);
  }

  /** Clears recorded events and calls' effect on later assertions: the clock moves on a minute. */
  public void quiet() {
    events.clear();
    clock.advance(Duration.ofMinutes(1));
  }

  public static CompositeAdminActionResult composite(Result<CompositeAdminActionResult> r) {
    return assertSuccess(r);
  }

  public static Set<Role> roles(Role... roles) {
    return Set.of(roles);
  }
}
