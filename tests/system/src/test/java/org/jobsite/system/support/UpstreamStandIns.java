package org.jobsite.system.support;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.jobsite.activitytracking.application.ActivityTrackingApplicationModule;
import org.jobsite.applicationtracking.application.ApplicationTrackingApplicationModule;
import org.jobsite.applicationtracking.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.matching.infrastructure.config.MatchingModule;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Stand-ins for the modules that are NOT built yet. Built modules (BC-01 … BC-11, BC-13) run for
 * real in the host; nothing of theirs is stubbed here.
 *
 * <ul>
 *   <li>BC-14 back-office: publishes #39 {@code SystemSettingChanged} ({@link
 *       PublishAsBackOffice}).
 *   <li>BC-11 matching runs for real since wave 5; only the test publisher {@link
 *       PublishAsMatching} remains (a second handler set of the real module).
 *   <li>BC-13 application-tracking runs for real since wave 6; its real #8 handler is wrapped by
 *       the test-only {@link PurgeFaultInjector} so T-SYS-12/13 can still inject faults (P14).
 *   <li>BC-12 job-discovery: the one AccountDeletion purger that is not built (BC-09, BC-10, BC-11
 *       and BC-13 run for real). It subscribes to #8 {@code AccountDeletionRequested} in its own
 *       schema's inbox and answers with #46 {@code SeekerDataPurged(<its context>)} from its own
 *       outbox, exactly as Saga_Catalog §2.2 steps 3a–3e prescribe (purge + ack in the inbox
 *       transaction, R-SAGA-2). Faults are injected per seeker through {@link PurgeFaults}, so the
 *       AccountDeletion compensation paths can be driven end to end.
 * </ul>
 *
 * Each stand-in is wired exactly like a real module (Foundations §5.6, §5.8): its own {@link
 * ModuleDescriptor} (schema with the kernel outbox/inbox), its own {@link HandlerSet} and the real
 * outbox {@link EventPublisher}; every event travels through the REAL {@code OutboxRelay}, {@code
 * InProcessMessageTransport} and the subscribers' {@code InboxProcessor}. They hold no business
 * logic. When one of these modules joins the host, the duplicate {@code ModuleDescriptor} fails
 * startup on purpose: remove its stand-in then.
 */
@Configuration(proxyBeanMethods = false)
public class UpstreamStandIns {

  public static final ModuleId BACK_OFFICE = new ModuleId("back-office");
  public static final ModuleId MATCHING = MatchingModule.ID;
  public static final ModuleId ACTIVITY_TRACKING = ActivityTrackingApplicationModule.ID;
  public static final ModuleId JOB_DISCOVERY = new ModuleId("job-discovery");
  public static final ModuleId APPLICATION_TRACKING = ApplicationTrackingApplicationModule.ID;

  /** Inbox handler of the BC-12 stand-in that consumes #28 JobSuspended (wave 3). */
  public static final String JOB_SUSPENDED_HANDLER = "job-discovery.SystemTestOnJobSuspended";

  /** Inbox handler of the BC-14 stand-in that consumes #34 PartnerOnboarded (wave 3). */
  public static final String PARTNER_ONBOARDED_HANDLER = "back-office.SystemTestOnPartnerOnboarded";

  /** Inbox handler name of a purger stand-in in {@code module}. */
  public static String purgeHandler(ModuleId module) {
    if (APPLICATION_TRACKING.equals(module)) {
      return OnAccountDeletionRequested.NAME; // the real BC-13 #8 handler (wave 6)
    }
    return module.folder() + ".SystemTestPurgeStandIn";
  }

  /** Publishes {@code event} from the BC-14 outbox (as {@code UpdateSystemSetting} would). */
  public record PublishAsBackOffice(IntegrationEvent event) implements Command<Void> {}

  /** Publishes {@code event} from the BC-11 outbox (used to send an ack out of order). */
  public record PublishAsMatching(IntegrationEvent event) implements Command<Void> {}

  /**
   * Publishes {@code event} from the real BC-10 outbox (a job-bound #37 no BC-10 source yields).
   */
  public record PublishAsActivityTracking(IntegrationEvent event) implements Command<Void> {}

  @Bean
  PurgeFaults systemTestPurgeFaults() {
    return new PurgeFaults();
  }

  /** Wraps the real BC-13 #8 handler with the per-seeker fault switch (P14). */
  @Bean
  static PurgeFaultInjector systemTestPurgeFaultInjector(
      org.springframework.beans.factory.ObjectProvider<PurgeFaults> faults) {
    return new PurgeFaultInjector(faults);
  }

  // ---------------------------------------------------------------- BC-14 back-office

  @Bean
  ModuleDescriptor backOfficeStandInModule() {
    return ModuleDescriptor.of(BACK_OFFICE);
  }

  @Bean
  HandlerSet backOfficeStandInHandlers(EventPublisherFactory publishers) {
    EventPublisher outbox = publishers.forModule(BACK_OFFICE);
    return new HandlerSet(
        BACK_OFFICE,
        List.of(new Publish<>(PublishAsBackOffice.class, outbox, PublishAsBackOffice::event)),
        List.of(),
        List.of(new Consume<>(PartnerOnboarded.class, PARTNER_ONBOARDED_HANDLER)));
  }

  // ---------------------------------------------------------------- AccountDeletion purgers

  /**
   * BC-11 runs for real (wave 5). This second {@link HandlerSet} of the real module id only carries
   * the test publisher {@link PublishAsMatching}: the frame of the command is the {@code matching}
   * module, so the kernel's publisher check (K-43) passes and the event is written to the real
   * {@code matching.outbox} (the kernel registry allows several sets per module).
   */
  @Bean
  HandlerSet matchingTestPublisherHandlers(EventPublisherFactory publishers) {
    EventPublisher outbox = publishers.forModule(MATCHING);
    return new HandlerSet(
        MATCHING,
        List.of(new Publish<>(PublishAsMatching.class, outbox, PublishAsMatching::event)),
        List.of(),
        List.of());
  }

  /**
   * BC-10 runs for real. Its real signals today carry no job (BC-12/BC-13 sources are not built),
   * so this second handler set of the real module id lets a wave 5 system test publish a job-bound
   * #37 through the real relay to the real BC-11 inbox.
   */
  @Bean
  HandlerSet activityTrackingTestPublisherHandlers(EventPublisherFactory publishers) {
    EventPublisher outbox = publishers.forModule(ACTIVITY_TRACKING);
    return new HandlerSet(
        ACTIVITY_TRACKING,
        List.of(
            new Publish<>(
                PublishAsActivityTracking.class, outbox, PublishAsActivityTracking::event)),
        List.of(),
        List.of());
  }

  @Bean
  ModuleDescriptor jobDiscoveryStandInModule() {
    return ModuleDescriptor.of(JOB_DISCOVERY);
  }

  @Bean
  HandlerSet jobDiscoveryStandInHandlers(
      EventPublisherFactory publishers, Clock clock, PurgeFaults faults) {
    HandlerSet purger =
        purger(JOB_DISCOVERY, PurgeContext.JD, publishers, clock, faults, List.of());
    List<IntegrationEventHandler<?>> subscribers =
        new java.util.ArrayList<>(purger.eventHandlers());
    subscribers.add(new Consume<>(JobSuspended.class, JOB_SUSPENDED_HANDLER));
    return new HandlerSet(JOB_DISCOVERY, purger.commandHandlers(), List.of(), subscribers);
  }

  private static HandlerSet purger(
      ModuleId module,
      PurgeContext context,
      EventPublisherFactory publishers,
      Clock clock,
      PurgeFaults faults,
      List<CommandHandler<?, ?>> commands) {
    return new HandlerSet(
        module,
        commands,
        List.of(),
        List.of(new PurgeAndAck(module, context, publishers.forModule(module), clock, faults)));
  }

  /** Consumes an event and does nothing: the PROCESSED inbox row is the evidence of delivery. */
  static final class Consume<E extends IntegrationEvent> implements IntegrationEventHandler<E> {

    private final Class<E> type;
    private final String name;

    Consume(Class<E> type, String name) {
      this.type = Objects.requireNonNull(type);
      this.name = Objects.requireNonNull(name);
    }

    @Override
    public Class<E> eventType() {
      return type;
    }

    @Override
    public String name() {
      return name;
    }

    @Override
    public Result<Void> handle(EventEnvelope<E> envelope) {
      return Result.success();
    }
  }

  /** Appends the command's event to the stand-in module's outbox in the command transaction. */
  static final class Publish<C extends Command<Void>> implements CommandHandler<C, Void> {

    private final Class<C> type;
    private final EventPublisher outbox;
    private final Function<C, IntegrationEvent> event;

    Publish(Class<C> type, EventPublisher outbox, Function<C, IntegrationEvent> event) {
      this.type = Objects.requireNonNull(type);
      this.outbox = Objects.requireNonNull(outbox);
      this.event = Objects.requireNonNull(event);
    }

    @Override
    public Class<C> commandType() {
      return type;
    }

    @Override
    public Result<Void> handle(C command) {
      outbox.publish(event.apply(command));
      return Result.success();
    }
  }

  /**
   * #8 → #46(context) from the stand-in's own outbox in the inbox transaction (Saga_Catalog §2.2
   * steps 3a–3e). Under an injected fault it rejects (business Failure → REJECTED, no ack) or
   * throws (FAILED, retried, DEAD after max-attempts) instead.
   */
  static final class PurgeAndAck implements IntegrationEventHandler<AccountDeletionRequested> {

    private final ModuleId module;
    private final PurgeContext context;
    private final EventPublisher outbox;
    private final Clock clock;
    private final PurgeFaults faults;

    PurgeAndAck(
        ModuleId module,
        PurgeContext context,
        EventPublisher outbox,
        Clock clock,
        PurgeFaults faults) {
      this.module = module;
      this.context = context;
      this.outbox = outbox;
      this.clock = clock;
      this.faults = faults;
    }

    @Override
    public Class<AccountDeletionRequested> eventType() {
      return AccountDeletionRequested.class;
    }

    @Override
    public String name() {
      return purgeHandler(module);
    }

    @Override
    public Result<Void> handle(EventEnvelope<AccountDeletionRequested> envelope) {
      AccountDeletionRequested e = envelope.payload();
      switch (faults.next(context, e.jobSeekerId().value())) {
        case REJECT -> {
          return Result.failure(
              Error.validation(
                  "SYSTEM_TEST_PURGE_REJECTED", "injected business failure of the stand-in"));
        }
        case THROW -> throw new IllegalStateException("injected purge failure of the stand-in");
        case ACK -> {
          outbox.publish(new SeekerDataPurged(e.jobSeekerId(), context, clock.instant()));
          return Result.success();
        }
        default -> throw new IllegalStateException("unknown fault");
      }
    }
  }
}
