package org.jobsite.cvjobanalysis.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.service.ExperienceCalculator;
import org.jobsite.cvjobanalysis.domain.service.ProfileBuilder;
import org.jobsite.cvjobanalysis.domain.service.SeekerProfileBuild;

/**
 * #4 / #5 / #48 / re-normalization: builds the Seeker Matching Profile from confirmed data only.
 */
public final class RebuildSeekerProfileHandler
    implements CommandHandler<RebuildSeekerProfile, Optional<Integer>> {

  private final CommandDependencies d;
  private final PurgeGuard guard;
  private final ProfileBuilder builder;

  public RebuildSeekerProfileHandler(CommandDependencies deps, PurgeGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.builder =
        new ProfileBuilder(
            deps.taxonomy(), new ExperienceCalculator(), new JobRequirementMergePolicy());
  }

  @Override
  public Class<RebuildSeekerProfile> commandType() {
    return RebuildSeekerProfile.class;
  }

  @Override
  public Result<Optional<Integer>> handle(RebuildSeekerProfile c) {
    if (guard.blocks(c.jobSeekerId(), "RebuildSeekerProfile")) {
      return Result.success(Optional.empty());
    }
    Result<Optional<ConfirmedSeekerData>> read =
        d.seekerProfiles().findConfirmedProfile(c.jobSeekerId());
    if (read.isFailure()) {
      return Result.failure(UpstreamFailures.map(read.error()));
    }
    if (read.value().isEmpty()) {
      return Result.failure(CvJobAnalysisErrors.seekerNotFound());
    }
    ConfirmedSeekerData data = read.value().get();
    if (!data.eligibleForMatching()) {
      return Result.success(Optional.empty());
    }
    TaxonomyVersion version = d.taxonomy().currentVersion();
    SeekerAnalysis existing = d.seekerAnalyses().findById(c.jobSeekerId()).orElse(null);
    if (existing != null && existing.isBuiltFrom(data.profileRevision(), version)) {
      return Result.success(Optional.empty());
    }
    Instant now = d.clock().instant();
    Result<SeekerProfileBuild> built = builder.buildSeekerProfile(data, now);
    if (built.isFailure()) {
      return Result.failure(built.error());
    }
    SeekerProfileBuild b = built.value();
    SeekerAnalysis analysis;
    if (existing == null) {
      analysis =
          SeekerAnalysis.firstBuild(
              c.jobSeekerId(), b.profile(), b.excluded(), version, data.profileRevision(), now);
    } else {
      analysis = existing;
      Result<Void> rebuilt =
          analysis.rebuild(b.profile(), b.excluded(), version, data.profileRevision(), now);
      if (rebuilt.isFailure()) {
        return Result.failure(rebuilt.error());
      }
    }
    d.seekerAnalyses().save(analysis);
    Events.publishProfile(d.events(), analysis);
    return Result.success(Optional.of(analysis.profileVersion()));
  }
}
