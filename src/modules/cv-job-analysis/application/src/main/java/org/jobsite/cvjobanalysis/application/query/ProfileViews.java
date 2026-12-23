package org.jobsite.cvjobanalysis.application.query;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.LanguageProficiencyView;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.api.WeightedSkillView;
import org.jobsite.cvjobanalysis.domain.model.JobAnalysis;
import org.jobsite.cvjobanalysis.domain.model.JobRequirementProfile;
import org.jobsite.cvjobanalysis.domain.model.LanguageProficiency;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.model.SeekerMatchingProfile;
import org.jobsite.cvjobanalysis.domain.model.WeightedSkill;

/** Maps the aggregates to the views of contracts.api. */
final class ProfileViews {

  private ProfileViews() {}

  static SeekerMatchingProfileView seeker(SeekerAnalysis a) {
    SeekerMatchingProfile p = a.profile();
    Map<String, Integer> byOccupation = new TreeMap<>();
    Integer total = null;
    if (p.experience() != null) {
      total = p.experience().totalYears();
      p.experience().yearsByOccupation().forEach((k, v) -> byOccupation.put(k.value(), v));
    }
    return new SeekerMatchingProfileView(
        a.id(),
        a.profileVersion(),
        a.builtFromTaxonomyVersion(),
        skills(p.normalizedSkills()),
        p.educationLevel(),
        p.trainingPrograms().stream().map(t -> t.value()).sorted().toList(),
        total,
        byOccupation,
        List.copyOf(p.locations()),
        p.salaryExpectation(),
        List.copyOf(p.workArrangements()),
        languages(p.languages()));
  }

  static JobRequirementProfileView job(JobAnalysis a) {
    JobRequirementProfile p = a.profile();
    return new JobRequirementProfileView(
        a.id(),
        a.employerId(),
        a.profileVersion(),
        a.builtFromTaxonomyVersion(),
        p.occupation() == null ? null : p.occupation().value(),
        skills(p.requiredSkills()),
        p.educationLevel(),
        p.trainingPrograms().stream().map(t -> t.value()).sorted().toList(),
        p.experienceRange(),
        p.location(),
        p.workArrangement(),
        p.salaryRange(),
        languages(p.languages()),
        p.genderRequirement() == null ? null : p.genderRequirement().name(),
        a.inferredFields().stream().map(Enum::name).sorted().toList());
  }

  private static List<WeightedSkillView> skills(Collection<WeightedSkill> skills) {
    return skills.stream()
        .sorted(Comparator.comparing((WeightedSkill s) -> s.skillCode().value()))
        .map(s ->
            new WeightedSkillView(
                s.skillCode().value(), s.importance().name(), s.skillType().name()))
        .toList();
  }

  private static List<LanguageProficiencyView> languages(Collection<LanguageProficiency> l) {
    return l.stream().map(x -> new LanguageProficiencyView(x.language(), x.levelCode())).toList();
  }
}
