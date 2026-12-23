package org.jobsite.employer.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.ResultAssertions.describe;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.application.EmployerApplicationModule;
import org.jobsite.employer.application.EmployerDependencies;
import org.jobsite.employer.application.EmployerSettings;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.application.process.EmployerVerificationProcess;
import org.jobsite.employer.application.process.VerificationAutoCheckWorker;
import org.jobsite.employer.application.process.VerificationStatusReconciler;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.employer.contracts.api.EmployerAdminReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.jobsite.employer.contracts.events.EmployerActivated;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;

/**
 * BC-05 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * EmployerApplicationModule.handlers(new EmployerDependencies(...))} on an {@link InMemoryBus},
 * repositories and the four domain ports replaced by the fakes of this package, {@link
 * MutableClock}, {@link SequentialIdGenerator}, a module-bound {@link RecordingEventPublisher}. The
 * {@code contracts.api} implementations are the module's facades over the same bus (K-47 provider
 * rule, plan rule 5). Incoming events go through {@link EnvelopeFactory} + {@code deliver} with the
 * subscriber names of package §9.1.
 *
 * <p>Seed helpers use public commands, facades, the worker and subscriber deliveries only; no
 * domain object is built by a test. Read-back of aggregates through the fakes is allowed (§10.3).
 */
public final class EmployerHarness {

  public static final Instant T0 = Instant.parse("2026-12-08T09:00:00Z");
  public static final ModuleId MODULE = new ModuleId("employer");
  public static final String ACTIVATION_SUBSCRIBER = "employer.UserAccountActivatedHandler";
  public static final String OPEN_VERIFICATION_SUBSCRIBER = "employer.OnEmployerActivated";
  public static final String PASSWORD = "Passw0rd!";
  public static final String COMPANY_NAME = "Acme Trading";

  /** The acting Verification Officer passed by BC-14 (G-XQ-12). */
  public static final UserAccountId OFFICER =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000f01"));

  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad01"));

  /** A registered employer and its first OWNER (the provisioned IAM account). */
  public record Registered(EmployerId employerId, UserAccountId owner, String companyId) {
    public Actor ownerActor() {
      return TestActors.employerOwner(owner);
    }
  }

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryEmployerRepository employers = new InMemoryEmployerRepository();
  public final InMemoryVerificationRequestRepository verificationRequests =
      new InMemoryVerificationRequestRepository();
  public final FakeIdentityProvisioning iam = new FakeIdentityProvisioning();
  public final NoUnitWatch unitWatch = new NoUnitWatch();
  public final FakeGovernmentRegistry registry = new FakeGovernmentRegistry(unitWatch);
  public final WatchingExecutor registryExecutor = new WatchingExecutor(unitWatch);
  public final FakeDocumentStore documents = new FakeDocumentStore(clock);
  public final FakeTaxonomyReader taxonomy = new FakeTaxonomyReader();

  public final EmployerDependencies deps;
  public final InMemoryBus bus;
  public final EmployerMembershipReader membershipReader;
  public final EmployerPublicProfileReader publicProfileReader;
  public final VerificationOfficerCommands officer;
  public final EmployerVerificationReader verificationReader;
  public final EmployerAdminCommands adminCommands;
  public final EmployerAdminReader adminReader;
  public final VerificationAutoCheckWorker worker;
  public final VerificationStatusReconciler reconciler;
  public final EmployerVerificationProcess verificationProcess;

  /** Envelopes of incoming events, ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicInteger mobiles = new AtomicInteger(1);
  private final AtomicLong users = new AtomicLong(0xB0001L);

  public EmployerHarness() {
    this(EmployerSettings.defaults());
  }

  /** The module with other settings (e.g. a short registry timeout, T-BC05-A29). */
  public EmployerHarness(EmployerSettings settings) {
    deps =
        new EmployerDependencies(
            employers,
            verificationRequests,
            iam,
            registry,
            documents,
            taxonomy,
            registryExecutor,
            settings,
            clock,
            ids,
            events);
    bus = InMemoryBus.of(EmployerApplicationModule.handlers(deps));
    membershipReader = EmployerApplicationModule.membershipReader(bus);
    publicProfileReader = EmployerApplicationModule.publicProfileReader(bus);
    officer = EmployerApplicationModule.verificationOfficerCommands(bus);
    verificationReader = EmployerApplicationModule.verificationReader(bus, bus);
    adminCommands = EmployerApplicationModule.adminCommands(bus);
    adminReader = EmployerApplicationModule.adminReader(bus);
    worker = EmployerApplicationModule.autoCheckWorker(deps, bus, bus);
    reconciler = EmployerApplicationModule.reconciler(deps, bus, bus);
    verificationProcess = EmployerApplicationModule.verificationProcess(bus);
    unitWatch.watch(bus::insideUnit);
  }

  // ------------------------------------------------------------------ registration

  /** A valid Step 1 command; email and mobile are unique per call. */
  public RegisterEmployerCommand registration(String companyId) {
    int n = mobiles.getAndIncrement();
    return new RegisterEmployerCommand(
        COMPANY_NAME,
        "owner" + n + "@acme.test",
        String.format("+9705990%05d", n),
        companyId,
        "REG-" + companyId,
        "VAT-" + companyId,
        PASSWORD.toCharArray(),
        Language.EN);
  }

  public Result<EmployerId> register(RegisterEmployerCommand command) {
    return bus.send(command);
  }

  public Registered givenRegistered(String companyId) {
    return givenRegistered(registration(companyId));
  }

  public Registered givenRegistered(RegisterEmployerCommand command) {
    Result<EmployerId> r = register(command);
    assertThat(r.isSuccess())
        .as("seed: register %s -> %s", command.companyId(), describe(r))
        .isTrue();
    return new Registered(r.value(), iam.lastCreated().id(), command.companyId());
  }

  // ------------------------------------------------------------------ activation (#45, own #20)

  public EventEnvelope<UserAccountActivated> userAccountActivated(
      UserAccountId account, AccountType type) {
    return envelopes.envelope(new UserAccountActivated(account, type, clock.instant()));
  }

  public Result<Void> deliverActivation(EventEnvelope<UserAccountActivated> envelope) {
    return bus.deliver(ACTIVATION_SUBSCRIBER, envelope);
  }

  public Registered givenActive(String companyId) {
    return givenActivated(givenRegistered(companyId));
  }

  public Registered givenActivated(Registered r) {
    Result<Void> d = deliverActivation(userAccountActivated(r.owner(), AccountType.EMPLOYER));
    assertThat(d.isSuccess()).as("seed: #45 for %s -> %s", r.companyId(), describe(d)).isTrue();
    return r;
  }

  /**
   * A new envelope (new eventId) of the last {@code EmployerActivated} the module published for E.
   */
  public EventEnvelope<EmployerActivated> ownActivatedEnvelope(EmployerId employerId) {
    List<EmployerActivated> activated =
        events.eventsOfType(EmployerActivated.class).stream()
            .filter(e -> e.employerId().equals(employerId))
            .toList();
    assertThat(activated).as("EmployerActivated published for %s", employerId).isNotEmpty();
    return envelopes.envelope(activated.get(activated.size() - 1));
  }

  public Result<Void> deliverOwnActivated(EmployerId employerId) {
    return bus.deliver(OPEN_VERIFICATION_SUBSCRIBER, ownActivatedEnvelope(employerId));
  }

  /** ACTIVE employer with an open request {@code AUTO_CHECK_PENDING} (#20 delivered once). */
  public Registered givenOpenRequest(String companyId) {
    Registered r = givenActive(companyId);
    Result<Void> d = deliverOwnActivated(r.employerId());
    assertThat(d.isSuccess()).as("seed: own #20 -> %s", describe(d)).isTrue();
    return r;
  }

  /**
   * Open request in {@code MANUAL_REVIEW} after one worker run with the default (stub) registry.
   */
  public Registered givenManualReview(String companyId) {
    Registered r = givenOpenRequest(companyId);
    worker.runOnce();
    assertThat(openCase(r.employerId()).state())
        .as("seed: manual review")
        .isEqualTo("MANUAL_REVIEW");
    return r;
  }

  /** Employer {@code VERIFIED} (MANUAL) through an officer approval. */
  public Registered givenVerified(String companyId) {
    Registered r = givenManualReview(companyId);
    Result<Void> a = officer.approve(r.employerId(), OFFICER);
    assertThat(a.isSuccess()).as("seed: approve -> %s", describe(a)).isTrue();
    return r;
  }

  // ------------------------------------------------------------------ members, documents

  public UserAccountId newUser() {
    return new UserAccountId(
        new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | users.getAndIncrement()));
  }

  public UserAccountId givenMember(Registered r, MembershipRole role) {
    UserAccountId u = newUser();
    Result<Void> a = bus.send(new AddMemberCommand(r.employerId(), u, role, r.ownerActor()));
    assertThat(a.isSuccess()).as("seed: add %s -> %s", role, describe(a)).isTrue();
    return u;
  }

  public static InputStream bytes(int n) {
    return new ByteArrayInputStream(new byte[n]);
  }

  public DocumentId givenDocument(Registered r, String displayName) {
    Result<DocumentId> u =
        bus.send(
            new UploadCompanyDocumentCommand(
                r.employerId(),
                CompanyDocumentType.REGISTRATION_CERTIFICATE,
                displayName,
                "application/pdf",
                1024,
                bytes(16),
                r.ownerActor()));
    assertThat(u.isSuccess()).as("seed: upload document -> %s", describe(u)).isTrue();
    return u.value();
  }

  // ------------------------------------------------------------------ read-back

  public Employer employer(EmployerId id) {
    return employers.get(id);
  }

  public VerificationCaseView openCase(EmployerId id) {
    return verificationReader
        .findOpenCase(id)
        .orElseThrow(() -> new AssertionError("no open verification case for " + id));
  }

  public List<VerificationRequest> requests(EmployerId id) {
    return verificationRequests.of(id);
  }

  public VerificationRequest latestRequest(EmployerId id) {
    List<VerificationRequest> all = requests(id);
    assertThat(all).as("verification requests of %s", id).isNotEmpty();
    return all.get(all.size() - 1);
  }

  public Optional<VerificationRequest> openRequest(EmployerId id) {
    return verificationReader
        .findOpenCase(id)
        .flatMap(c ->
            requests(id).stream()
                .filter(r -> r.id().value().equals(c.verificationRequestId()))
                .findFirst());
  }

  /** Recorded events of one type for one employer, in order. */
  public <E extends IntegrationEvent> List<E> events(Class<E> type, EmployerId id) {
    return events.eventsOfType(type).stream()
        .filter(e -> e.aggregateId().equals(id.value().toString()))
        .toList();
  }

  /** All recorded events for one employer, in order. */
  public List<IntegrationEvent> eventsFor(EmployerId id) {
    return events.events().stream()
        .filter(e -> e.aggregateId().equals(id.value().toString()))
        .toList();
  }

  public static URI url(String s) {
    return URI.create(s);
  }
}
