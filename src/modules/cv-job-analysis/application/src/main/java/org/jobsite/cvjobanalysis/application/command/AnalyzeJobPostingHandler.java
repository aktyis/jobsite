package org.jobsite.cvjobanalysis.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.JobAnalysis;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.service.ExperienceCalculator;
import org.jobsite.cvjobanalysis.domain.service.JobDescriptionAnalysis;
import org.jobsite.cvjobanalysis.domain.service.JobPostingAnalyzer;
import org.jobsite.cvjobanalysis.domain.service.JobProfileBuild;
import org.jobsite.cvjobanalysis.domain.service.PostingFingerprint;
import org.jobsite.cvjobanalysis.domain.service.ProfileBuilder;
import org.jobsite.cvjobanalysis.domain.service.SkillNormalizer;

/** #22 / #23 / re-normalization: builds the Job Requirement Profile of one posting. */
public final class AnalyzeJobPostingHandler
    implements CommandHandler<AnalyzeJobPosting, Optional<Integer>> {

  private final CommandDependencies d;
  private final JobPostingAnalyzer analyzer;
  private final ProfileBuilder builder;

  public AnalyzeJobPostingHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    SkillNormalizer normalizer = new SkillNormalizer(deps.taxonomy(), deps.similarity());
    this.analyzer =
        new JobPostingAnalyzer(
            deps.languageModel(), normalizer, deps.taxonomy(), deps.similarity());
    this.builder =
        new ProfileBuilder(
            deps.taxonomy(), new ExperienceCalculator(), new JobRequirementMergePolicy());
  }

  @Override
  public Class<AnalyzeJobPosting> commandType() {
    return AnalyzeJobPosting.class;
  }

  @Override
  public Result<Optional<Integer>> handle(AnalyzeJobPosting c) {
    Result<Optional<PostingData>> read = d.jobPostings().findById(c.jobPostingId());
    if (read.isFailure()) {
      return Result.failure(UpstreamFailures.map(read.error()));
    }
    if (read.value().isEmpty()) {
      return Result.failure(CvJobAnalysisErrors.jobPostingNotFound());
    }
    PostingData data = read.value().get();
    TaxonomyVersion version = d.taxonomy().currentVersion();
    String fingerprint = PostingFingerprint.of(data);
    JobAnalysis existing = d.jobAnalyses().findById(c.jobPostingId()).orElse(null);
    if (existing != null && existing.isBuiltFrom(fingerprint, version)) {
      return Result.success(Optional.empty());
    }
    ConfidencePolicy policy = d.settings().currentConfidencePolicy();
    Result<JobDescriptionAnalysis> analysed =
        analyzer.analyze(
            data.title(), data.titleLanguage(), data.summary(), data.summaryLanguage(), policy);
    if (analysed.isFailure()) {
      return Result.failure(analysed.error());
    }
    Result<JobProfileBuild> built = builder.buildJobProfile(data, analysed.value());
    if (built.isFailure()) {
      return Result.failure(built.error());
    }
    JobProfileBuild b = built.value();
    Instant now = d.clock().instant();
    JobAnalysis analysis;
    if (existing == null) {
      analysis =
          JobAnalysis.firstBuild(
              c.jobPostingId(),
              data.employerId(),
              b.profile(),
              b.inferredCodes(),
              b.inferredFields(),
              b.excluded(),
              version,
              fingerprint,
              now);
    } else {
      analysis = existing;
      Result<Void> rebuilt =
          analysis.rebuild(
              b.profile(),
              b.inferredCodes(),
              b.inferredFields(),
              b.excluded(),
              version,
              fingerprint,
              now);
      if (rebuilt.isFailure()) {
        return Result.failure(rebuilt.error());
      }
    }
    d.jobAnalyses().save(analysis);
    Events.publishProfile(d.events(), analysis);
    return Result.success(Optional.of(analysis.profileVersion()));
  }
}
