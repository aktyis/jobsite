package org.jobsite.kernel.integration.support;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;

/** Integration events of the fixture modules (Foundations §3.2, §5.4). */
public final class FixtureEvents {
  private FixtureEvents() {}

  /**
   * Published by kernel-alpha; subscribed by two kernel-beta handlers and one kernel-gamma handler.
   */
  @IntegrationEventType(name = "AlphaItemCreated", version = 1, aggregateType = "AlphaItem")
  public record AlphaItemCreated(String itemId, String label) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return itemId;
    }
  }

  /** Published by kernel-alpha in sequences; subscribed by kernel-beta and kernel-gamma. */
  @IntegrationEventType(name = "AlphaStepped", version = 1, aggregateType = "AlphaItem")
  public record AlphaStepped(String itemId, int step) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return itemId;
    }
  }

  /** Published by kernel-alpha; no subscriber anywhere (K-54). */
  @IntegrationEventType(name = "AlphaNoticed", version = 1, aggregateType = "AlphaItem")
  public record AlphaNoticed(String itemId) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return itemId;
    }
  }

  /** Published by kernel-beta's command handler; no subscriber. */
  @IntegrationEventType(name = "BetaItemCreated", version = 1, aggregateType = "BetaItem")
  public record BetaItemCreated(String itemId) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return itemId;
    }
  }

  /** Published (or attempted) by kernel-beta's query handler; no subscriber (K-42). */
  @IntegrationEventType(name = "BetaNoticed", version = 1, aggregateType = "BetaItem")
  public record BetaNoticed(String itemId) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return itemId;
    }
  }

  /** Published by every fixture event handler while it handles an event (K-62, K-66). */
  @IntegrationEventType(name = "SubscriberReacted", version = 1, aggregateType = "Subscriber")
  public record SubscriberReacted(String itemId, String handlerName) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return itemId;
    }
  }
}
