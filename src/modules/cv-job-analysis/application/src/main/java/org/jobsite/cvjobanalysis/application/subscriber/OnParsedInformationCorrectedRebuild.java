package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.RebuildReason;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfile;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfileHandler;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;

/** #5 ParsedInformationCorrected: rebuild the seeker profile. */
public final class OnParsedInformationCorrectedRebuild
    implements IntegrationEventHandler<ParsedInformationCorrected> {

  public static final String NAME = Subscribers.PREFIX + "OnParsedInformationCorrectedRebuild";

  private final RebuildSeekerProfileHandler handler;

  public OnParsedInformationCorrectedRebuild(RebuildSeekerProfileHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<ParsedInformationCorrected> eventType() {
    return ParsedInformationCorrected.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ParsedInformationCorrected> envelope) {
    ParsedInformationCorrected e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new RebuildSeekerProfile(e.jobSeekerId(), RebuildReason.PARSE_CONFIRMED)));
  }
}
