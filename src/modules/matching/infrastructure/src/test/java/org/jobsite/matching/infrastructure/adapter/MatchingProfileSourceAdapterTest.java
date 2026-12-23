package org.jobsite.matching.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.api.WeightedSkillView;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SkillImportance;
import org.jobsite.matching.domain.model.SkillType;
import org.jobsite.matching.domain.model.WeightedSkill;
import org.jobsite.matching.domain.port.JobProfileSnapshot;
import org.jobsite.matching.domain.port.SeekerProfileSnapshot;
import org.junit.jupiter.api.Test;

class MatchingProfileSourceAdapterTest {

  private final MatchingProfileReader reader = mock(MatchingProfileReader.class);
  private final MatchingProfileSourceAdapter adapter =
      new MatchingProfileSourceAdapter(Beans.provider(MatchingProfileReader.class, reader));
  private final JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
  private final JobPostingId job = new JobPostingId(UUID.randomUUID());
  private final EmployerId employer = new EmployerId(UUID.randomUUID());

  private SeekerMatchingProfileView seekerView(Integer years) {
    return new SeekerMatchingProfileView(
        seeker,
        3,
        new TaxonomyVersion(1),
        List.of(
            new WeightedSkillView("S1", "PRIMARY", "HARD"),
            new WeightedSkillView("S2", "NOT_AN_IMPORTANCE", "HARD")),
        new EducationLevel("BACHELOR", 3),
        List.of("T1"),
        years,
        Map.of("OCC1", 4),
        List.of(),
        null,
        List.of(),
        List.of());
  }

  private JobRequirementProfileView jobView(String gender) {
    return new JobRequirementProfileView(
        job,
        employer,
        2,
        new TaxonomyVersion(1),
        "OCC1",
        List.of(new WeightedSkillView("S1", "REQUIRED", "SOFT")),
        null,
        List.of(),
        new ExperienceRange(2, null),
        null,
        null,
        null,
        List.of(),
        gender,
        List.of());
  }

  @Test
  void seekerProfileIsMappedWithItsVersion() {
    when(reader.findSeekerMatchingProfile(seeker)).thenReturn(Optional.of(seekerView(7)));
    SeekerProfileSnapshot s = adapter.seekerProfile(seeker).value().orElseThrow();
    assertThat(s.profileVersion()).isEqualTo(3);
    assertThat(s.profile().skills())
        .as("a skill with an unmapped enum is dropped")
        .containsExactly(
            new WeightedSkill(new SkillCode("S1"), SkillImportance.PRIMARY, SkillType.HARD));
    assertThat(s.profile().experience().totalYears()).isEqualTo(7);
    assertThat(s.profile().experience().yearsByOccupation()).hasSize(1);
    assertThat(s.profile().educationLevel().rank()).isEqualTo(3);
    assertThat(s.profile().trainingPrograms()).hasSize(1);
  }

  @Test
  void unknownExperienceStaysUnknown() {
    when(reader.findSeekerMatchingProfile(seeker)).thenReturn(Optional.of(seekerView(null)));
    assertThat(adapter.seekerProfile(seeker).value().orElseThrow().profile().experience()).isNull();
  }

  @Test
  void jobProfileIsMappedWithVersionAndEmployer() {
    when(reader.findJobRequirementProfile(job)).thenReturn(Optional.of(jobView("FEMALE")));
    JobProfileSnapshot s = adapter.jobProfile(job).value().orElseThrow();
    assertThat(s.profileVersion()).isEqualTo(2);
    assertThat(s.employerId()).isEqualTo(employer);
    assertThat(s.profile().occupation().value()).isEqualTo("OCC1");
    assertThat(s.profile().genderRequirement()).isEqualTo(GenderRequirement.FEMALE);
  }

  @Test
  void genderIsCarriedOnlyForMaleAndFemale() {
    assertThat(MatchingProfileSourceAdapter.gender("MALE")).isEqualTo(GenderRequirement.MALE);
    assertThat(MatchingProfileSourceAdapter.gender("FEMALE")).isEqualTo(GenderRequirement.FEMALE);
    assertThat(MatchingProfileSourceAdapter.gender("ANY")).isNull();
    assertThat(MatchingProfileSourceAdapter.gender(null)).isNull();
  }

  @Test
  void unknownProfilesAreEmpty() {
    when(reader.findSeekerMatchingProfile(seeker)).thenReturn(Optional.empty());
    when(reader.findJobRequirementProfile(job)).thenReturn(Optional.empty());
    assertThat(adapter.seekerProfile(seeker).value()).isEmpty();
    assertThat(adapter.jobProfile(job).value()).isEmpty();
  }

  @Test
  void anUpstreamFailureIsUnavailable() {
    when(reader.findSeekerMatchingProfile(seeker)).thenThrow(new IllegalStateException("down"));
    when(reader.findJobRequirementProfile(job)).thenThrow(new IllegalStateException("down"));
    assertThat(adapter.seekerProfile(seeker).error().code())
        .isEqualTo(MatchingErrors.UPSTREAM_UNAVAILABLE);
    assertThat(adapter.jobProfile(job).error().code())
        .isEqualTo(MatchingErrors.UPSTREAM_UNAVAILABLE);
  }
}
