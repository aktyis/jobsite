package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.Resume;

/** Handles {@link ApplyParseSuggestionsCommand}. */
public final class ApplyParseSuggestionsHandler
    implements CommandHandler<ApplyParseSuggestionsCommand, Void> {

  private final Seekers seekers;
  private final SectionMapper mapper;
  private final EventPublisher events;
  private final Clock clock;
  private final IdGenerator ids;

  public ApplyParseSuggestionsHandler(
      Seekers seekers, SectionMapper mapper, EventPublisher events, Clock clock, IdGenerator ids) {
    this.seekers = seekers;
    this.mapper = mapper;
    this.events = events;
    this.clock = clock;
    this.ids = ids;
  }

  @Override
  public Class<ApplyParseSuggestionsCommand> commandType() {
    return ApplyParseSuggestionsCommand.class;
  }

  @Override
  public Result<Void> handle(ApplyParseSuggestionsCommand c) {
    List<UUID> accepted = c.accepted() == null ? List.of() : c.accepted();
    List<UUID> rejected = c.rejected() == null ? List.of() : c.rejected();
    Map<UUID, String> corrected = new LinkedHashMap<>();
    if (c.corrected() != null) {
      for (CorrectedField f : c.corrected()) {
        if (f == null || f.fieldId() == null) {
          return Result.failure(JobSeekerProfileErrors.fieldInvalid());
        }
        corrected.put(f.fieldId(), f.correctedValue());
      }
    }
    Result<UUID> r =
        seekers.change(
            c.jobSeekerId(),
            s -> {
              Resume current = s.currentResume();
              Result<Void> applied =
                  s.applySuggestionDecisions(
                      accepted, corrected, rejected, mapper::activeSkill, ids, clock.instant());
              if (applied.isFailure()) {
                return Result.failure(applied.error());
              }
              return Result.success(current == null ? null : current.id().value());
            });
    if (r.isFailure()) {
      return Result.failure(r.error());
    }
    events.publish(new ProfileUpdated(c.jobSeekerId(), List.of("SKILLS")));
    if (!corrected.isEmpty()) {
      events.publish(
          new ParsedInformationCorrected(
              c.jobSeekerId(), r.value(), new ArrayList<>(corrected.keySet())));
    }
    return Result.success();
  }
}
