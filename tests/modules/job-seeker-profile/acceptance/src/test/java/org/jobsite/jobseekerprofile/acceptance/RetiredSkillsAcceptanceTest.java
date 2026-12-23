package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.SQL;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.WELDING;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2 — {@code TaxonomyUpdated} (#36) flags retired skills, one seeker per transaction
 * (INV-BC04-03, US-56 AC2; Q-BC04-PL-03: the inbox handler writes one {@code retired_skill_task}
 * per holder, the {@code RetiredSkillFlagRunner} sends one {@code FlagRetiredSkills} per task). The
 * InMemoryBus enforces that the handler does not send its own module's commands (K-47).
 */
@Tag("BC-04")
class RetiredSkillsAcceptanceTest {

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private JobSeekerId seekerWithSkills(String email, String mobile, String... skills) {
    JobSeekerId id = jsp.givenActiveSeeker(email, mobile);
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(skills));
    return id;
  }

  private static boolean retired(MyProfileDto p, String code) {
    return p.skills().stream()
        .filter(s -> s.skillCode().equals(code))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no skill " + code))
        .retired();
  }

  @Test
  @DisplayName(
      "T-BC04-A20 AC-BC04-08 INV-BC04-03 #36 (SKILL, S1, RETIRED) with S1 held by 2 seekers: after the handler and the runner both keep the entry flagged retired; a RENAMED change is ignored; nobody else is touched; no event")
  void flagsHolders() {
    JobSeekerId a = seekerWithSkills("a@example.ps", "+970599000001", WELDING, JAVA);
    JobSeekerId b = seekerWithSkills("b@example.ps", "+970599000002", WELDING);
    JobSeekerId c = seekerWithSkills("c@example.ps", "+970599000003", SQL);
    jsp.taxonomy.retire(WELDING);
    jsp.events.clear();

    assertSuccess(
        jsp.deliverTaxonomyUpdated(
            4,
            List.of(
                new TaxonomyChange(TaxonomyItemType.SKILL, WELDING, ChangeType.RETIRED),
                new TaxonomyChange(TaxonomyItemType.SKILL, SQL, ChangeType.RENAMED),
                new TaxonomyChange(TaxonomyItemType.OCCUPATION, JAVA, ChangeType.RETIRED))));
    jsp.retiredSkillFlagRunner.run();

    assertThat(retired(jsp.profile(a), WELDING)).isTrue();
    assertThat(retired(jsp.profile(a), JAVA)).isFalse();
    assertThat(retired(jsp.profile(b), WELDING)).isTrue();
    assertThat(retired(jsp.profile(c), SQL)).isFalse();
    assertThat(jsp.profile(a).skills()).hasSize(2);
    assertThat(jsp.retiredSkillTasks.size()).as("tasks consumed by the runner").isZero();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A20 Q-BC04-PL-03 the handler itself changes no seeker (one aggregate per transaction): before the runner runs, entries are not yet flagged and one task per holder exists")
  void handlerOnlyWritesTasks() {
    JobSeekerId a = seekerWithSkills("a@example.ps", "+970599000001", WELDING);
    seekerWithSkills("b@example.ps", "+970599000002", WELDING);

    assertSuccess(
        jsp.deliverTaxonomyUpdated(
            4, List.of(new TaxonomyChange(TaxonomyItemType.SKILL, WELDING, ChangeType.RETIRED))));

    assertThat(jsp.retiredSkillTasks.size()).isEqualTo(2);
    assertThat(retired(jsp.profile(a), WELDING)).isFalse();
  }

  @Test
  @DisplayName(
      "Saga Catalog §10 taxonomy release flow, idempotent per (seeker, taxonomyVersion): the same release delivered again (new eventId) adds no task; a second runner pass changes nothing")
  void idempotent() {
    JobSeekerId a = seekerWithSkills("a@example.ps", "+970599000001", WELDING);
    List<TaxonomyChange> changes =
        List.of(new TaxonomyChange(TaxonomyItemType.SKILL, WELDING, ChangeType.RETIRED));
    assertSuccess(jsp.deliverTaxonomyUpdated(4, changes));
    assertSuccess(jsp.deliverTaxonomyUpdated(4, changes));
    assertThat(jsp.retiredSkillTasks.size()).isOne();

    jsp.retiredSkillFlagRunner.run();
    jsp.retiredSkillFlagRunner.run();

    assertThat(retired(jsp.profile(a), WELDING)).isTrue();
    assertThat(jsp.profile(a).skills()).hasSize(1);
  }

  @Test
  @DisplayName("T-BC04-A20 a release without SKILL/RETIRED changes writes no task")
  void irrelevantRelease() {
    seekerWithSkills("a@example.ps", "+970599000001", WELDING);

    assertSuccess(
        jsp.deliverTaxonomyUpdated(
            5,
            List.of(
                new TaxonomyChange(TaxonomyItemType.SKILL, WELDING, ChangeType.RENAMED),
                new TaxonomyChange(TaxonomyItemType.SKILL, WELDING, ChangeType.SYNONYM_CHANGED))));

    assertThat(jsp.retiredSkillTasks.size()).isZero();
  }
}
