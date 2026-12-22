package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.ArrayList;
import java.util.Currency;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.ParseDecision;
import org.jobsite.cvjobanalysis.domain.port.SeekerPreferences;
import org.jobsite.cvjobanalysis.domain.port.SeekerProfileReader;
import org.jobsite.cvjobanalysis.domain.port.SeekerSkill;
import org.jobsite.cvjobanalysis.domain.port.TrainingRef;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.springframework.beans.factory.ObjectProvider;

/** BC-04 as the {@link SeekerProfileReader} port (resolved at call time). */
public final class SeekerProfileReaderAdapter implements SeekerProfileReader {

  private static final System.Logger LOG =
      System.getLogger(SeekerProfileReaderAdapter.class.getName());

  private final ObjectProvider<org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader>
      upstream;

  public SeekerProfileReaderAdapter(
      ObjectProvider<org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<Optional<ConfirmedSeekerData>> findConfirmedProfile(JobSeekerId id) {
    Optional<ConfirmedSeekerProfile> read;
    try {
      read = upstream.getObject().findConfirmedProfile(id);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "BC-04 profile read failed: " + e.getClass().getName());
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
    // a mapping error is a data bug, not an outage: it propagates instead of being retried as one
    return Result.success(read.map(this::map));
  }

  @Override
  public Result<List<ParseDecision>> findParseDecisions(JobSeekerId id, ResumeId resumeId) {
    List<org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto> read;
    try {
      read = upstream.getObject().findParseDecisions(id, resumeId.value());
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "BC-04 decision read failed: " + e.getClass().getName());
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
    return Result.success(
        read.stream()
            .map(d -> new ParseDecision(d.fieldId(), d.decision(), d.correctedValue()))
            .toList());
  }

  private ConfirmedSeekerData map(ConfirmedSeekerProfile p) {
    List<SeekerSkill> skills = new ArrayList<>();
    p.skills()
        .forEach(s ->
            skills.add(
                new SeekerSkill(
                    new SkillCode(s.skillCode()),
                    importance(s.importance()),
                    type(s.skillType()))));
    List<String> education =
        p.education().stream().map(e -> e.educationLevel()).filter(Objects::nonNull).toList();
    List<TrainingRef> training =
        p.training().stream()
            .map(t ->
                new TrainingRef(
                    t.trainingProgramCode() == null
                        ? null
                        : new TrainingProgramCode(t.trainingProgramCode()),
                    t.title()))
            .toList();
    List<ExperiencePeriod> experience =
        p.experience().stream()
            .filter(e -> e.from() != null)
            .map(e ->
                new ExperiencePeriod(
                    e.from(),
                    e.to(),
                    e.occupationCode() == null ? null : new OccupationCode(e.occupationCode())))
            .toList();
    return new ConfirmedSeekerData(
        p.jobSeekerId(),
        p.eligibleForMatching(),
        p.profileRevision(),
        skills,
        education,
        training,
        experience,
        location(p.currentLocation()),
        preferences(p.preferences()));
  }

  private static SeekerPreferences preferences(PreferencesDto p) {
    if (p == null) {
      return null;
    }
    List<Location> locations = new ArrayList<>();
    if (p.locations() != null) {
      p.locations()
          .forEach(l -> {
            Location loc = location(l);
            if (loc != null) {
              locations.add(loc);
            }
          });
    }
    Set<WorkArrangement> arrangements = new LinkedHashSet<>();
    if (p.workArrangements() != null) {
      for (String a : p.workArrangements()) {
        try {
          arrangements.add(WorkArrangement.valueOf(a));
        } catch (IllegalArgumentException | NullPointerException e) {
          // an arrangement this module does not know is not part of the profile
        }
      }
    }
    return new SeekerPreferences(
        locations,
        p.salaryMin(),
        p.salaryMax(),
        p.currency() == null ? null : Currency.getInstance(p.currency()),
        arrangements);
  }

  private static Location location(LocationDto l) {
    if (l == null || l.governorate() == null || l.governorate().isBlank()) {
      return null;
    }
    return new Location(l.governorate(), l.locality());
  }

  private static SkillImportance importance(String s) {
    return "PRIMARY".equals(s) ? SkillImportance.PRIMARY : SkillImportance.SECONDARY;
  }

  private static SkillType type(String s) {
    return "SOFT".equals(s) ? SkillType.SOFT : SkillType.HARD;
  }
}
