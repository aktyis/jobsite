package org.jobsite.notification.application;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.notification.application.command.ChangeSmsOptInHandler;
import org.jobsite.notification.application.command.CommandDependencies;
import org.jobsite.notification.application.command.DeleteNotificationHandler;
import org.jobsite.notification.application.command.DeletionSnapshots;
import org.jobsite.notification.application.command.EraseDeletionSnapshotHandler;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.MarkAllNotificationsReadHandler;
import org.jobsite.notification.application.command.MarkNotificationReadHandler;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.application.command.NotificationSettings;
import org.jobsite.notification.application.command.RecordDeliveryFailureHandler;
import org.jobsite.notification.application.command.SendDeliveryHandler;
import org.jobsite.notification.application.command.SendDigestHandler;
import org.jobsite.notification.application.command.UnsubscribeHandler;
import org.jobsite.notification.application.command.UpdateNotificationPreferencesHandler;
import org.jobsite.notification.application.command.UpdateTemplateHandler;
import org.jobsite.notification.application.process.DeletionSnapshotSweeper;
import org.jobsite.notification.application.process.DeliveryWorker;
import org.jobsite.notification.application.process.DigestScheduler;
import org.jobsite.notification.application.query.CountUnreadHandler;
import org.jobsite.notification.application.query.GetNotificationPreferencesHandler;
import org.jobsite.notification.application.query.GetNotificationViewHandler;
import org.jobsite.notification.application.query.GetTemplateHandler;
import org.jobsite.notification.application.query.InAppViews;
import org.jobsite.notification.application.query.ListMyNotificationsHandler;
import org.jobsite.notification.application.query.ListTemplatesHandler;
import org.jobsite.notification.application.query.PreviewTemplateHandler;
import org.jobsite.notification.application.query.SearchDeliveryLogHandler;
import org.jobsite.notification.application.subscriber.OnAccountDeletionCompleted;
import org.jobsite.notification.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.notification.application.subscriber.OnAccountLocked;
import org.jobsite.notification.application.subscriber.OnApplicationStatusChanged;
import org.jobsite.notification.application.subscriber.OnEmployerDeactivated;
import org.jobsite.notification.application.subscriber.OnEmployerReactivated;
import org.jobsite.notification.application.subscriber.OnEmployerRegistered;
import org.jobsite.notification.application.subscriber.OnEmployerVerificationFailed;
import org.jobsite.notification.application.subscriber.OnEmployerVerificationRejected;
import org.jobsite.notification.application.subscriber.OnEmployerVerificationRevoked;
import org.jobsite.notification.application.subscriber.OnEmployerVerified;
import org.jobsite.notification.application.subscriber.OnJobApplied;
import org.jobsite.notification.application.subscriber.OnJobDeadlineExtended;
import org.jobsite.notification.application.subscriber.OnJobExpired;
import org.jobsite.notification.application.subscriber.OnJobSeekerDeactivated;
import org.jobsite.notification.application.subscriber.OnJobSeekerReactivated;
import org.jobsite.notification.application.subscriber.OnJobSeekerRegistered;
import org.jobsite.notification.application.subscriber.OnJobSuspended;
import org.jobsite.notification.application.subscriber.OnMatchGenerated;
import org.jobsite.notification.application.subscriber.OnOnboardingLevelCompleted;
import org.jobsite.notification.application.subscriber.OnResumeParsed;
import org.jobsite.notification.application.subscriber.OnResumeParsingFailed;
import org.jobsite.notification.application.subscriber.OnSavedSearchMatched;
import org.jobsite.notification.application.subscriber.OnShortlistGenerated;
import org.jobsite.notification.application.subscriber.OnWeeklyRecommendationsIssued;

/** Composition of the BC-15 application layer (Foundations section 5.6, seam TS-1). */
public final class NotificationApplicationModule {

  public static final ModuleId ID = new ModuleId("notification");

  private NotificationApplicationModule() {}

  /** The handler set with the package defaults. */
  public static HandlerSet handlers(NotificationDependencies deps) {
    return handlers(deps, NotificationSettings.DEFAULT);
  }

  public static HandlerSet handlers(NotificationDependencies deps, NotificationSettings settings) {
    Objects.requireNonNull(deps, "deps");
    Objects.requireNonNull(settings, "settings");
    CommandDependencies c = commandDependencies(deps, settings);
    NotificationDispatcher dispatcher = new NotificationDispatcher(c);
    DeletionSnapshots snapshots = new DeletionSnapshots(c);
    JobTitles titles = new JobTitles(deps.jobs());
    InAppViews views = new InAppViews(deps.templates());

    List<CommandHandler<?, ?>> commands =
        List.of(
            new SendDeliveryHandler(c, snapshots),
            new RecordDeliveryFailureHandler(c),
            new SendDigestHandler(c),
            new EraseDeletionSnapshotHandler(snapshots),
            new ChangeSmsOptInHandler(c),
            new UnsubscribeHandler(c),
            new UpdateNotificationPreferencesHandler(c),
            new MarkNotificationReadHandler(c),
            new MarkAllNotificationsReadHandler(c),
            new DeleteNotificationHandler(c),
            new UpdateTemplateHandler(c));
    List<QueryHandler<?, ?>> queries =
        List.of(
            new GetNotificationPreferencesHandler(deps.preferences(), deps.channelPolicy()),
            new ListMyNotificationsHandler(deps.inAppReads(), views),
            new CountUnreadHandler(deps.inAppReads()),
            new GetNotificationViewHandler(deps.inApp(), views),
            new GetTemplateHandler(deps.templates()),
            new ListTemplatesHandler(deps.templates()),
            new PreviewTemplateHandler(deps.templates()),
            new SearchDeliveryLogHandler(deps.deliveryLog()));
    List<IntegrationEventHandler<?>> events =
        List.of(
            new OnJobSeekerRegistered(dispatcher),
            new OnOnboardingLevelCompleted(dispatcher),
            new OnAccountDeletionRequested(snapshots),
            new OnJobSeekerDeactivated(dispatcher),
            new OnJobSeekerReactivated(dispatcher),
            new OnAccountDeletionCompleted(snapshots),
            new OnResumeParsed(dispatcher),
            new OnResumeParsingFailed(dispatcher),
            new OnMatchGenerated(dispatcher, titles),
            new OnShortlistGenerated(dispatcher, titles),
            new OnWeeklyRecommendationsIssued(dispatcher),
            new OnEmployerRegistered(dispatcher),
            new OnEmployerVerified(dispatcher),
            new OnEmployerVerificationFailed(dispatcher),
            new OnEmployerDeactivated(dispatcher),
            new OnEmployerVerificationRejected(dispatcher),
            new OnEmployerVerificationRevoked(dispatcher),
            new OnEmployerReactivated(dispatcher),
            new OnJobDeadlineExtended(),
            new OnJobExpired(dispatcher, titles),
            new OnJobSuspended(dispatcher),
            new OnSavedSearchMatched(dispatcher, titles),
            new OnJobApplied(dispatcher, titles),
            new OnApplicationStatusChanged(dispatcher, titles),
            new OnAccountLocked(dispatcher));
    return new HandlerSet(ID, commands, queries, events);
  }

  private static CommandDependencies commandDependencies(
      NotificationDependencies deps, NotificationSettings settings) {
    return new CommandDependencies(
        deps.templates(),
        deps.preferences(),
        deps.inApp(),
        deps.deliveries(),
        deps.digestItems(),
        deps.deletionConfirmations(),
        deps.channelPolicy(),
        deps.contacts(),
        deps.employerRecipients(),
        deps.jobs(),
        deps.gateway(),
        deps.unsubscribeTokens(),
        deps.clock(),
        deps.ids(),
        deps.events(),
        deps.recipientLock(),
        settings);
  }

  public static DeliveryWorker deliveryWorker(NotificationDependencies deps, CommandBus commands) {
    return deliveryWorker(deps, commands, NotificationSettings.DEFAULT);
  }

  public static DeliveryWorker deliveryWorker(
      NotificationDependencies deps, CommandBus commands, NotificationSettings settings) {
    return new DeliveryWorker(commands, deps.deliveries(), deps.clock(), deps.ids(), settings);
  }

  public static DigestScheduler digestScheduler(
      NotificationDependencies deps, CommandBus commands) {
    return digestScheduler(deps, commands, NotificationSettings.DEFAULT);
  }

  public static DigestScheduler digestScheduler(
      NotificationDependencies deps, CommandBus commands, NotificationSettings settings) {
    return new DigestScheduler(commands, deps.digestItems(), deps.ids(), settings);
  }

  public static DeletionSnapshotSweeper deletionSnapshotSweeper(
      NotificationDependencies deps, CommandBus commands) {
    return deletionSnapshotSweeper(deps, commands, NotificationSettings.DEFAULT);
  }

  public static DeletionSnapshotSweeper deletionSnapshotSweeper(
      NotificationDependencies deps, CommandBus commands, NotificationSettings settings) {
    return new DeletionSnapshotSweeper(
        commands, deps.deletionConfirmations(), deps.clock(), deps.ids(), settings);
  }
}
