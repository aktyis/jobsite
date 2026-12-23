package org.jobsite.cvjobanalysis.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.event.JobRequirementProfileRebuilt;
import org.jobsite.cvjobanalysis.domain.event.SeekerMatchingProfileRebuilt;
import org.junit.jupiter.api.Test;

class AnalysisAggregatesTest {

  private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");

  private static SeekerMatchingProfile seekerProfile() {
    return SeekerMatchingProfile.of(
            Set.of(new WeightedSkill(new SkillCode("S1"), SkillImportance.PRIMARY, SkillType.HARD)),
            null,
            Set.of(),
            null,
            Set.of(),
            null,
            Set.of(),
            Set.of())
        .value();
  }

  @Test
  void u36SeekerRebuildIncrementsVersion() {
    JobSeekerId id = new JobSeekerId(UUID.randomUUID());
    SeekerAnalysis a =
        SeekerAnalysis.firstBuild(id, seekerProfile(), List.of(), new TaxonomyVersion(1), 5, NOW);
    assertThat(a.profileVersion()).isEqualTo(1);
    assertThat(a.pullDomainEvents()).containsExactly(new SeekerMatchingProfileRebuilt(id, 1, NOW));
    assertThat(a.isBuiltFrom(5, new TaxonomyVersion(1))).isTrue();
    assertThat(a.isBuiltFrom(6, new TaxonomyVersion(1))).isFalse();
    assertThat(a.isBuiltFrom(5, new TaxonomyVersion(2))).isFalse();
    assertThat(a.usedCodes()).containsExactly(new TaxonomyCodeRef(TaxonomyItemType.SKILL, "S1"));
    SeekerAnalysis v3 =
        SeekerAnalysis.restore(
            id, seekerProfile(), 3, new TaxonomyVersion(1), 5, List.of(), NOW, 2);
    v3.rebuild(seekerProfile(), List.of(), new TaxonomyVersion(2), 6, NOW.plusSeconds(1));
    assertThat(v3.profileVersion()).isEqualTo(4);
    assertThat(v3.builtFromProfileRevision()).isEqualTo(6);
    assertThat(v3.pullDomainEvents())
        .containsExactly(new SeekerMatchingProfileRebuilt(id, 4, NOW.plusSeconds(1)));
  }

  private static JobRequirementProfile jobProfile() {
    return JobRequirementProfile.of(
            new OccupationCode("O1"),
            Set.of(
                new WeightedSkill(new SkillCode("S1"), SkillImportance.REQUIRED, SkillType.HARD)),
            null,
            Set.of(),
            null,
            null,
            WorkArrangement.PHYSICAL,
            null,
            Set.of(),
            null)
        .value();
  }

  @Test
  void u37JobRebuild() {
    JobPostingId id = new JobPostingId(UUID.randomUUID());
    EmployerId emp = new EmployerId(UUID.randomUUID());
    JobAnalysis a =
        JobAnalysis.firstBuild(
            id,
            emp,
            jobProfile(),
            Set.of(),
            Set.of(),
            List.of(),
            new TaxonomyVersion(1),
            "fp1",
            NOW);
    assertThat(a.profileVersion()).isEqualTo(1);
    assertThat(a.isBuiltFrom("fp1", new TaxonomyVersion(1))).isTrue();
    assertThat(a.isBuiltFrom("fp2", new TaxonomyVersion(1))).isFalse();
    assertThat(a.usedCodes())
        .contains(
            new TaxonomyCodeRef(TaxonomyItemType.SKILL, "S1"),
            new TaxonomyCodeRef(TaxonomyItemType.OCCUPATION, "O1"));
    a.pullDomainEvents();
    a.rebuild(jobProfile(), Set.of(), Set.of(), List.of(), new TaxonomyVersion(2), "fp2", NOW);
    assertThat(a.profileVersion()).isEqualTo(2);
    assertThat(a.pullDomainEvents()).containsExactly(new JobRequirementProfileRebuilt(id, 2, NOW));
  }
}
