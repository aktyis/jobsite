package org.jobsite.backoffice.application;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.jobsite.backoffice.application.command.AdminCommandSupport;
import org.jobsite.backoffice.application.command.BackOfficeCommands;
import org.jobsite.backoffice.application.process.AdminFollowUpRetrier;
import org.jobsite.backoffice.application.process.VerificationQueueAgeMonitor;
import org.jobsite.backoffice.application.process.VerificationQueueMetrics;
import org.jobsite.backoffice.application.query.AdminQueries;
import org.jobsite.backoffice.application.subscriber.OnEmployerVerificationFailed;
import org.jobsite.backoffice.application.subscriber.OnEmployerVerified;
import org.jobsite.backoffice.application.subscriber.OnMatchingWeightsChanged;
import org.jobsite.backoffice.application.subscriber.OnPartnerOnboarded;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;

/** Composition of the BC-14 application layer (Foundations section 5.6, seam TS-2). */
public final class BackOfficeApplicationModule {

  public static final ModuleId ID = new ModuleId("back-office");

  /** Default of {@code jobsite.back-office.follow-up.retry-interval}. */
  public static final Duration DEFAULT_RETRY_INTERVAL = Duration.ofMinutes(5);

  private BackOfficeApplicationModule() {}

  /** The handler set with the package default retry interval. */
  public static HandlerSet handlers(BackOfficeDependencies deps) {
    return handlers(deps, DEFAULT_RETRY_INTERVAL);
  }

  /** {@code retryInterval} is when a follow-up stored by a command is first retried. */
  public static HandlerSet handlers(BackOfficeDependencies deps, Duration retryInterval) {
    Objects.requireNonNull(deps, "deps");
    Objects.requireNonNull(retryInterval, "retryInterval");
    AdminCommandSupport support = new AdminCommandSupport(deps.forCommands(), retryInterval);
    List<IntegrationEventHandler<?>> events =
        List.of(
            new OnEmployerVerificationFailed(deps.verificationQueue(), deps.verification()),
            new OnEmployerVerified(deps.verificationQueue()),
            new OnMatchingWeightsChanged(
                deps.locks(), deps.auditEntries(), support.executor(), deps.ids()),
            new OnPartnerOnboarded(deps.partners()));
    return new HandlerSet(
        ID, BackOfficeCommands.handlers(support), AdminQueries.handlers(deps.forQueries()), events);
  }

  /** The follow-up retrier (a scheduler calls {@code run()}). */
  public static AdminFollowUpRetrier followUpRetrier(
      BackOfficeDependencies deps,
      CommandBus commands,
      Duration retryInterval,
      Duration giveUpAfter,
      int batch) {
    return new AdminFollowUpRetrier(
        deps.followUps(), commands, deps.clock(), deps.ids(), retryInterval, giveUpAfter, batch);
  }

  /** The queue age monitor (a scheduler calls {@code run()}). */
  public static VerificationQueueAgeMonitor verificationQueueAgeMonitor(
      BackOfficeDependencies deps, VerificationQueueMetrics metrics, int slaWorkingDays) {
    return new VerificationQueueAgeMonitor(
        deps.verificationQueue(), metrics, deps.clock(), slaWorkingDays);
  }
}
