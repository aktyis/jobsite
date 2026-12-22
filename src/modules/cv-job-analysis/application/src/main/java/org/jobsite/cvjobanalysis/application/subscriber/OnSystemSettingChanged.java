package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.UpdateConfidenceThreshold;
import org.jobsite.cvjobanalysis.application.command.UpdateConfidenceThresholdHandler;

/** #39 SystemSettingChanged: only the low-confidence threshold of this module is of interest. */
public final class OnSystemSettingChanged implements IntegrationEventHandler<SystemSettingChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnSystemSettingChanged";

  private final UpdateConfidenceThresholdHandler handler;

  public OnSystemSettingChanged(UpdateConfidenceThresholdHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<SystemSettingChanged> eventType() {
    return SystemSettingChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<SystemSettingChanged> envelope) {
    SystemSettingChanged e = envelope.payload();
    if (!UpdateConfidenceThresholdHandler.SETTING_KEY.equals(e.settingKey())) {
      return Result.success();
    }
    return Subscribers.outcome(
        handler.handle(new UpdateConfidenceThreshold(e.newValue(), envelope.occurredAt())));
  }
}
