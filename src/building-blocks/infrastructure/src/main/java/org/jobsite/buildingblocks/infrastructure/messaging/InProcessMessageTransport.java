package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.InboxStore;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.application.messaging.Subscription;
import org.jobsite.buildingblocks.application.messaging.SubscriptionRegistry;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * In-process {@link MessageTransport} (Foundations §6.2 item 4): one inbox row per subscription,
 * written in one short transaction per subscriber module ({@code REQUIRES_NEW}, independent of the
 * relay's transaction). Every subscriber module is attempted; if any failed, the first failure is
 * rethrown (others suppressed), so the relay keeps the outbox row PENDING and retries; inboxes that
 * already have the row ignore the repeat (dedupe, K-60).
 */
public final class InProcessMessageTransport implements MessageTransport {

  private final InboxStore inbox;
  private final SubscriptionRegistry subscriptions;
  private final TransactionTemplate perSubscriber;
  private final MessagingSignals signals;

  /** Creates the transport. */
  public InProcessMessageTransport(
      InboxStore inbox,
      SubscriptionRegistry subscriptions,
      PlatformTransactionManager transactions,
      MessagingSignals signals) {
    this.inbox = Objects.requireNonNull(inbox, "inbox");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.signals = Objects.requireNonNull(signals, "signals");
    this.perSubscriber = new TransactionTemplate(transactions);
    this.perSubscriber.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  public void deliver(ModuleId source, OutboxRecord record) {
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(record, "record");
    Map<ModuleId, List<Subscription>> byModule = new LinkedHashMap<>();
    for (Subscription s : subscriptions.subscribersOf(record.envelope().eventType())) {
      byModule.computeIfAbsent(s.subscriber(), k -> new ArrayList<>()).add(s);
    }
    RuntimeException failure = null;
    for (Map.Entry<ModuleId, List<Subscription>> entry : byModule.entrySet()) {
      ModuleId subscriber = entry.getKey();
      try {
        perSubscriber.executeWithoutResult(status ->
            entry
                .getValue()
                .forEach(s -> inbox.receive(subscriber, s.handlerName(), source, record)));
        signals.inboxReceived(subscriber);
      } catch (RuntimeException e) {
        if (failure == null) {
          failure = e;
        } else {
          failure.addSuppressed(e);
        }
      }
    }
    if (failure != null) {
      throw failure;
    }
  }
}
