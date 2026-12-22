package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.matching.application.command.ApplyJobPreferences;
import org.jobsite.matching.application.command.ApplyJobPreferencesHandler;

/** #6 JobPreferencesChanged (the envelope time orders the writers). */
public final class OnJobPreferencesChanged
    implements IntegrationEventHandler<JobPreferencesChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnJobPreferencesChanged";

  private final ApplyJobPreferencesHandler handler;

  public OnJobPreferencesChanged(ApplyJobPreferencesHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobPreferencesChanged> eventType() {
    return JobPreferencesChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobPreferencesChanged> envelope) {
    JobPreferencesChanged e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new ApplyJobPreferences(
                e.jobSeekerId(), PreferenceMapper.map(e.preferences()), envelope.occurredAt())));
  }
}
