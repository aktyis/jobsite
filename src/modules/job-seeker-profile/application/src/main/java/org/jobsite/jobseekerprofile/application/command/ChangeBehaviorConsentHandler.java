package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import java.time.Instant;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;

/** Handles {@link ChangeBehaviorConsentCommand}. */
public final class ChangeBehaviorConsentHandler
    implements CommandHandler<ChangeBehaviorConsentCommand, Void> {

  private final Seekers seekers;
  private final EventPublisher events;
  private final Clock clock;

  public ChangeBehaviorConsentHandler(Seekers seekers, EventPublisher events, Clock clock) {
    this.seekers = seekers;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<ChangeBehaviorConsentCommand> commandType() {
    return ChangeBehaviorConsentCommand.class;
  }

  @Override
  public Result<Void> handle(ChangeBehaviorConsentCommand c) {
    Instant now = clock.instant();
    Result<Boolean> r =
        seekers.change(c.jobSeekerId(), s -> s.changeBehaviorConsent(c.consentGiven(), now));
    if (r.isFailure()) {
      return Result.failure(r.error());
    }
    if (r.value()) {
      events.publish(new BehaviorConsentChanged(c.jobSeekerId(), c.consentGiven(), now));
    }
    return Result.success();
  }
}
