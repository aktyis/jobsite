package org.jobsite.matching.application.query;

import java.util.Comparator;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.matching.domain.model.FitInsight;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.WeightedSkill;

/** Builds the employer-facing card of a seeker (no name, no contact: INV-BC11-31). */
public final class CandidateCards {

  private CandidateCards() {}

  /** A card with the fit of a match; {@code match} may be null (no job context). */
  public static CandidateCardView of(SeekerMatchingView view, Match match) {
    SeekerMatchingProfile profile = view.profile() == null ? null : view.seekerInput().profile();
    FitInsight insight = match == null ? null : match.fitInsight();
    return new CandidateCardView(
        view.jobSeekerId(),
        match == null ? null : match.score().overall(),
        insight == null ? null : insight.overallFit(),
        insight == null ? List.of() : insight.strengths(),
        insight == null ? List.of() : insight.gaps(),
        profile == null
            ? List.of()
            : profile.skills().stream()
                .map(WeightedSkill::code)
                .map(SkillCode::value)
                .sorted()
                .toList(),
        profile == null || profile.educationLevel() == null
            ? null
            : profile.educationLevel().code(),
        profile == null || profile.experience() == null ? null : profile.experience().totalYears(),
        profile == null
            ? List.of()
            : profile.locations().stream()
                .sorted(
                    Comparator.comparing(Location::governorateCode)
                        .thenComparing(l -> String.valueOf(l.localityCode())))
                .toList(),
        profile == null ? null : profile.salaryExpectation(),
        null);
  }
}
