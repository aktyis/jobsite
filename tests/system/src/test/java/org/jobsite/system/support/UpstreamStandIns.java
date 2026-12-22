package org.jobsite.system.support;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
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
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Stand-ins for the modules that are NOT built yet (wave 2 integration). Built modules (BC-01 …
 * BC-06) run for real in the host; nothing of theirs is stubbed here.
 *
 * <ul>
 *   <li>BC-14 back-office: publishes #39 {@code SystemSettingChanged} ({@link
 *       PublishAsBackOffice}).
 *   <li>BC-09 cv-job-analysis, BC-10 activity-tracking, BC-11 matching, BC-12 job-discovery, BC-13
 *       application-tracking: the five AccountDeletion purgers that are not built. Each subscribes
 *       to #8 {@code AccountDeletionRequested} in its own schema's inbox and answers with #46
 *       {@code SeekerDataPurged(<its context>)} from its own outbox, exactly as Saga_Catalog §2.2
 *       steps 3a–3e prescribe (purge + ack in the inbox transaction, R-SAGA-2). Faults are injected
 *       per seeker through {@link PurgeFaults}, so the AccountDeletion compensation paths can be
 *       driven end to end.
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
  public static final ModuleId CV_JOB_ANALYSIS = new ModuleId("cv-job-analysis");
  public static final ModuleId ACTIVITY_TRACKING = new ModuleId("activity-tracking");
  public static final ModuleId MATCHING = new ModuleId("matching");
  public static final ModuleId JOB_DISCOVERY = new ModuleId("job-discovery");
  public static final ModuleId APPLICATION_TRACKING = new ModuleId("application-tracking");

  /** Inbox handler of the BC-12 stand-in that consumes #28 JobSuspended (wave 3). */
  public static final String JOB_SUSPENDED_HANDLER = "job-discovery.SystemTestOnJobSuspended";

  /** Inbox handler of the BC-14 stand-in that consumes #34 PartnerOnboarded (wave 3). */
  public static final String PARTNER_ONBOARDED_HANDLER = "back-office.SystemTestOnPartnerOnboarded";

  /** Inbox handler name of a purger stand-in in {@code module}. */
  public static String purgeHandler(ModuleId module) {
    return module.folder() + ".SystemTestPurgeStandIn";
  }

  /** Publishes {@code event} from the BC-14 outbox (as {@code UpdateSystemSetting} would). */
  public record PublishAsBackOffice(IntegrationEvent event) implements Command<Void> {}

  /** Publishes {@code event} from the BC-11 outbox (used to send an ack out of order). */
  public record PublishAsMatching(IntegrationEvent event) implements Command<Void> {}

  @Bean
  PurgeFaults systemTestPurgeFaults() {
    return new PurgeFaults();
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

  @Bean
  ModuleDescriptor cvJobAnalysisStandInModule() {
    return ModuleDescriptor.of(CV_JOB_ANALYSIS);
  }

  @Bean
  HandlerSet cvJobAnalysisStandInHandlers(
      EventPublisherFactory publishers, Clock clock, PurgeFaults faults) {
    return purger(CV_JOB_ANALYSIS, PurgeContext.CVA, publishers, clock, faults, List.of());
  }

  @Bean
  ModuleDescriptor activityTrackingStandInModule() {
    return ModuleDescriptor.of(ACTIVITY_TRACKING);
  }

  @Bean
  HandlerSet activityTrackingStandInHandlers(
      EventPublisherFactory publishers, Clock clock, PurgeFaults faults) {
    return purger(ACTIVITY_TRACKING, PurgeContext.ACT, publishers, clock, faults, List.of());
  }

  @Bean
  ModuleDescriptor matchingStandInModule() {
    return ModuleDescriptor.of(MATCHING);
  }

  @Bean
  HandlerSet matchingStandInHandlers(
      EventPublisherFactory publishers, Clock clock, PurgeFaults faults) {
    EventPublisher outbox = publishers.forModule(MATCHING);
    return purger(
        MATCHING,
        PurgeContext.MR,
        publishers,
        clock,
        faults,
        List.of(new Publish<>(PublishAsMatching.class, outbox, PublishAsMatching::event)));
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

  @Bean
  ModuleDescriptor applicationTrackingStandInModule() {
    return ModuleDescriptor.of(APPLICATION_TRACKING);
  }

  @Bean
  HandlerSet applicationTrackingStandInHandlers(
      EventPublisherFactory publishers, Clock clock, PurgeFaults faults) {
    return purger(APPLICATION_TRACKING, PurgeContext.APP, publishers, clock, faults, List.of());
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
