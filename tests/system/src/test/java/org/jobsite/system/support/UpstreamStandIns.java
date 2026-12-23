package org.jobsite.system.support;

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
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.jobdiscovery.application.JobDiscoveryApplicationModule;
import org.jobsite.jobdiscovery.application.subscriber.OnJobSuspended;
import org.jobsite.matching.infrastructure.config.MatchingModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Test seams of the host. Every module BC-01 … BC-14 runs for real; no module is stubbed here (the
 * BC-14 stand-in was removed in wave 7, P3-W7a-UNLOCK).
 *
 * <ul>
 *   <li>BC-11 matching runs for real since wave 5; only the test publisher {@link
 *       PublishAsMatching} remains (a second handler set of the real module).
 *   <li>BC-13 application-tracking runs for real since wave 6; its real #8 handler is wrapped by
 *       the test-only {@link PurgeFaultInjector} so T-SYS-12/13 can still inject faults (P14).
 *   <li>BC-12 job-discovery runs for real since wave 6b (P3-W6b-UNLOCK): {@link
 *       #JOB_SUSPENDED_HANDLER} and {@link #purgeHandler} address its real handlers; OpenSearch is
 *       a Testcontainer ({@link SystemTestConfiguration}).
 * </ul>
 *
 * Each seam is wired exactly like a real handler set (Foundations §5.6, §5.8): its own {@link
 * HandlerSet} for a real module id and the real outbox {@link EventPublisher}; every event travels
 * through the REAL {@code OutboxRelay}, {@code InProcessMessageTransport} and the subscribers'
 * {@code InboxProcessor}. They hold no business logic.
 */
@Configuration(proxyBeanMethods = false)
public class UpstreamStandIns {

  public static final ModuleId MATCHING = MatchingModule.ID;
  public static final ModuleId ACTIVITY_TRACKING = ActivityTrackingApplicationModule.ID;
  public static final ModuleId JOB_DISCOVERY = JobDiscoveryApplicationModule.ID;
  public static final ModuleId APPLICATION_TRACKING = ApplicationTrackingApplicationModule.ID;

  /** Inbox handler of the real BC-12 consumer of #28 JobSuspended (T-SYS-63). */
  public static final String JOB_SUSPENDED_HANDLER = OnJobSuspended.NAME;

  /** Inbox handler name of the real #8 purger of {@code module} (BC-13 and BC-12). */
  public static String purgeHandler(ModuleId module) {
    if (APPLICATION_TRACKING.equals(module)) {
      return OnAccountDeletionRequested.NAME; // the real BC-13 #8 handler (wave 6a)
    }
    if (JOB_DISCOVERY.equals(module)) {
      return org.jobsite.jobdiscovery.application.subscriber.OnAccountDeletionRequested.NAME;
    }
    throw new IllegalArgumentException("no real purger of " + module);
  }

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
}
