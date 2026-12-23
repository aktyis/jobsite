package org.jobsite.notification.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.notification.acceptance.support.ResultAssertions.describe;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.notification.application.NotificationApplicationModule;
import org.jobsite.notification.application.NotificationDependencies;
import org.jobsite.notification.application.process.DeletionSnapshotSweeper;
import org.jobsite.notification.application.process.DeliveryWorker;
import org.jobsite.notification.application.process.DigestScheduler;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.JobInfo;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TemplateId;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.TypePreference;

/**
 * BC-15 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * NotificationApplicationModule.handlers(new NotificationDependencies(...))} on an {@link
 * InMemoryBus}, repositories and ports replaced by the fakes of this package, {@link MutableClock},
 * {@link SequentialIdGenerator} and a module-bound {@link RecordingEventPublisher} behind a {@link
 * FaultyEventPublisher}. The three processes are driven synchronously ({@code runOnce()}, no
 * scheduler). Incoming events go through {@link EnvelopeFactory} and {@link #deliver}, which
 * emulates the inbox transaction: every in-memory store is snapshotted first and restored when the
 * handler fails or throws (the bus does not roll fakes back). The delivery helpers really hand the
 * envelope to the named handler: a helper that fails before delivery would make a test unpassable,
 * so none of them has a precondition of its own.
 *
 * <p>The clock is {@link MutableClock}; every time a test asserts is read from it. The seeded
 * templates are one AR / EN pair per catalog key and allowed channel ({@link Fixtures}); no test
 * asserts production wording. All fixtures are built in the constructor (call it from
 * {@code @BeforeEach}), never in field initialisers of a test class.
 */
public final class NotificationHarness {

  /** A Wednesday morning, UTC: far from midnight, so "today" is one calendar day for a test. */
  public static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");

  public static final ModuleId MODULE = new ModuleId("notification");

  public static final String MOBILE = "+970591234523";
  public static final String MASKED_MOBILE = "+97059*****23";
  public static final String MASKED_EMAIL = "s***@e***.ps";

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);
  public final FaultyEventPublisher publisher = new FaultyEventPublisher(events);

  public final InMemoryNotificationTemplateRepository templates =
      new InMemoryNotificationTemplateRepository();
  public final InMemoryNotificationPreferencesRepository preferences =
      new InMemoryNotificationPreferencesRepository();
  public final InMemoryInAppNotificationRepository inApps =
      new InMemoryInAppNotificationRepository();
  public final InMemoryDeliveryRepository deliveries = new InMemoryDeliveryRepository();
  public final InMemoryDigestItemRepository digests = new InMemoryDigestItemRepository();
  public final InMemoryDeletionConfirmationRepository deletions =
      new InMemoryDeletionConfirmationRepository();
  public final FakeContactLookupPort contacts = new FakeContactLookupPort();
  public final FakeEmployerRecipientsPort members = new FakeEmployerRecipientsPort();
  public final FakeJobInfoPort jobs = new FakeJobInfoPort();
  public final RecordingNotificationGateway gateway = new RecordingNotificationGateway();
  public final FakeUnsubscribeTokens tokens = new FakeUnsubscribeTokens();
  public final FakeRecipientLock locks = new FakeRecipientLock();

  public final NotificationDependencies deps;
  public final InMemoryBus bus;
  public final DeliveryWorker worker;
  public final DigestScheduler digestScheduler;
  public final DeletionSnapshotSweeper sweeper;

  /** Envelopes of incoming events, event ids far from the module's own id sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong seq = new AtomicLong(0xB0001L);
  private final AtomicLong counter = new AtomicLong(1);

  /** An employer and the accounts of its members, OWNER first. */
  public record Employer(EmployerId id, List<UserAccountId> members) {}

  public NotificationHarness() {
    deps =
        new NotificationDependencies(
            templates,
            preferences,
            inApps,
            deliveries,
            digests,
            deletions,
            Fixtures.productionPolicy(),
            contacts,
            members,
            jobs,
            gateway,
            tokens,
            clock,
            ids,
            publisher,
            inApps,
            deliveries,
            locks);
    bus = InMemoryBus.of(NotificationApplicationModule.handlers(deps));
    worker = NotificationApplicationModule.deliveryWorker(deps, bus);
    digestScheduler = NotificationApplicationModule.digestScheduler(deps, bus);
    sweeper = NotificationApplicationModule.deletionSnapshotSweeper(deps, bus);
    seedTemplates();
  }

  // ------------------------------------------------------------------ templates

  private void seedTemplates() {
    for (Fixtures.Spec s : Fixtures.specs()) {
      for (Language language : Language.values()) {
        addTemplate(s.key(), Channel.EMAIL, language, s.params());
        if (s.inApp()) {
          addTemplate(s.key(), Channel.IN_APP, language, s.params());
        }
        if (s.sms()) {
          addTemplate(s.key(), Channel.SMS, language, s.params());
        }
      }
    }
    for (Language language : Language.values()) {
      addTemplate("digest", Channel.EMAIL, language, List.of("unsubscribeUrl"));
    }
  }

  /**
   * A template whose body is {@code [LANG] key {{p1}} {{p2}}} and whose subject is {@code [LANG]
   * subject:key}.
   */
  public void addTemplate(String key, Channel channel, Language language, List<String> params) {
    String tag = "[" + language + "] ";
    StringBuilder body =
        new StringBuilder(tag).append(channel == Channel.SMS ? "sms " : "body ").append(key);
    params.forEach(p -> body.append(" {{").append(p).append("}}"));
    String subject = channel == Channel.SMS ? null : tag + "subject:" + key;
    templates.save(
        assertSuccess(
            NotificationTemplate.create(
                new TemplateId(ids.newUuid()),
                new TemplateKey(key),
                channel,
                language,
                subject,
                body.toString(),
                java.util.Set.copyOf(params),
                null,
                clock.instant())));
  }

  // ------------------------------------------------------------------ transaction emulation

  private List<Snapshottable> stores() {
    return List.of(templates, preferences, inApps, deliveries, digests, deletions);
  }

  /**
   * Runs the named subscriber like one inbox row: a {@code Failure} or an exception rolls the
   * in-memory stores back (the exception is rethrown). Shallow images: aggregates mutated in place
   * are restored only by the real rollback of the integration tests.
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

  /** The handler of the envelope's payload: {@code notification.On<EventName>} (package §9.1). */
  public static String handlerOf(IntegrationEvent event) {
    return "notification.On" + event.getClass().getSimpleName();
  }

  /** Wraps the event in a new envelope (new event id) at the current clock time. */
  public <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return envelopes.envelope(event);
  }

  /** Delivers an envelope to the handler of its payload type. */
  public Result<Void> deliver(EventEnvelope<?> envelope) {
    return deliver(handlerOf(envelope.payload()), envelope);
  }

  /** A new envelope for the event, delivered (every call has a new event id). */
  public Result<Void> receive(IntegrationEvent event) {
    return deliver(envelope(event));
  }

  /** Delivers a new envelope and expects Success. */
  public void receiveOk(IntegrationEvent event) {
    Result<Void> r = receive(event);
    assertThat(r.isSuccess()).as("seed: %s -> %s", event, describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ processes

  /** One tick of the delivery worker. */
  public void runWorker() {
    worker.runOnce();
  }

  /**
   * Runs the worker, then moves the clock on by {@code step}, {@code rounds} times: the way a
   * retrying delivery is driven (the lease of a claimed row is shorter than every step used).
   */
  public void runWorkerRounds(int rounds, Duration step) {
    for (int i = 0; i < rounds; i++) {
      worker.runOnce();
      clock.advance(step);
    }
  }

  // ------------------------------------------------------------------ identities and actors

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

  public JobSeekerId newSeekerId() {
    return new JobSeekerId(nextUuid());
  }

  public JobPostingId newJob() {
    return new JobPostingId(nextUuid());
  }

  public EmployerId newEmployerId() {
    return new EmployerId(nextUuid());
  }

  public UserAccountId newUser() {
    return new UserAccountId(nextUuid());
  }

  public Actor actorOf(UserAccountId user) {
    return TestActors.jobSeeker(user);
  }

  public Actor adminActor() {
    return TestActors.admin(true);
  }

  // ------------------------------------------------------------------ seeding

  private String uniqueName(String prefix) {
    return prefix + counter.getAndIncrement();
  }

  /** A seeker whose BC-01 contact is a verified email, a verified mobile and language AR. */
  public JobSeekerId seeker() {
    JobSeekerId seeker = newSeekerId();
    contact(
        new UserAccountId(seeker.value()),
        uniqueName("seeker") + "@example.ps",
        true,
        MOBILE,
        true,
        Language.AR);
    return seeker;
  }

  public UserAccountId account(JobSeekerId seeker) {
    return new UserAccountId(seeker.value());
  }

  public void contact(
      UserAccountId user,
      String email,
      boolean emailVerified,
      String mobile,
      boolean mobileVerified,
      Language language) {
    contacts.put(user, email, emailVerified, mobile, mobileVerified, language);
  }

  /** The email address the fake contact lookup holds for the account. */
  public String emailOf(UserAccountId user) {
    return contacts
        .find(user)
        .value()
        .map(c -> c.email())
        .orElseThrow(() -> new AssertionError("no contact for " + user));
  }

  /**
   * An employer with {@code n} members (OWNER first) that all have a verified email, language EN.
   */
  public Employer employer(int n) {
    EmployerId id = newEmployerId();
    List<UserAccountId> accounts = new java.util.ArrayList<>();
    for (int i = 0; i < n; i++) {
      UserAccountId user = newUser();
      contact(user, uniqueName("member") + "@corp.ps", true, MOBILE, true, Language.EN);
      accounts.add(user);
    }
    members.members(id, accounts);
    return new Employer(id, accounts);
  }

  public JobPostingId employerJob(Employer employer, String title) {
    JobPostingId job = newJob();
    jobs.put(new JobInfo(job, employer.id(), title, Language.EN));
    return job;
  }

  public JobPostingId employerJob(EmployerId employer, String title) {
    JobPostingId job = newJob();
    jobs.put(new JobInfo(job, employer, title, Language.EN));
    return job;
  }

  public JobPostingId partnerJob(String title) {
    JobPostingId job = newJob();
    jobs.put(new JobInfo(job, null, title, Language.EN));
    return job;
  }

  /** Writes a (possibly stale) preference of the user, keeping what is already stored. */
  public void preference(
      UserAccountId user,
      NotificationType type,
      boolean emailEnabled,
      boolean inAppEnabled,
      EmailFrequency frequency) {
    NotificationPreferences existing = preferences.find(user).orElse(null);
    Map<NotificationType, TypePreference> byType = new HashMap<>();
    SmsOptIn sms = new SmsOptIn(false, null);
    long version = 0;
    if (existing != null) {
      byType.putAll(existing.byType());
      sms = existing.smsOptIn();
      version = existing.version();
    }
    byType.put(type, new TypePreference(emailEnabled, inAppEnabled, frequency));
    preferences.save(NotificationPreferences.restore(user, byType, sms, version));
  }

  // ------------------------------------------------------------------ reads (test access)

  public List<InAppNotification> inApp(UserAccountId user) {
    return inApps.allOf(user);
  }

  public List<InAppNotification> inApp(UserAccountId user, NotificationType type) {
    return inApps.allOf(user).stream().filter(i -> i.type() == type).toList();
  }

  public List<Delivery> deliveriesOf(UserAccountId user) {
    return deliveries.findByRecipient(user).stream()
        .sorted(
            java.util.Comparator.comparing(Delivery::createdAt).thenComparing(d -> d.id().value()))
        .toList();
  }

  public List<Delivery> deliveriesOf(UserAccountId user, NotificationType type, Channel channel) {
    return deliveriesOf(user).stream()
        .filter(d -> d.type() == type && d.channel() == channel)
        .toList();
  }

  public Delivery onlyDelivery(UserAccountId user, NotificationType type, Channel channel) {
    List<Delivery> all = deliveriesOf(user, type, channel);
    assertThat(all).as("deliveries of %s %s %s", user, type, channel).hasSize(1);
    return all.get(0);
  }

  public List<DigestItem> digestOf(UserAccountId user) {
    return digests.allOf(user);
  }

  /** Total rows the dispatcher writes: in-app items, deliveries and digest items. */
  public int rowCount() {
    return inApps.size() + deliveries.size() + digests.size();
  }

  public Delivery refreshed(Delivery d) {
    return deliveries.findById(d.id()).orElseThrow();
  }

  public static void assertStatus(Delivery d, DeliveryStatus status) {
    assertThat(d.status()).as("delivery %s %s", d.type(), d.channel()).isEqualTo(status);
  }
}
