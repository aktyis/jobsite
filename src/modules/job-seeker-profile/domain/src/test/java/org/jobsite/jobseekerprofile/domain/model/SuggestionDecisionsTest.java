package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.domain.model.Seekers.T0;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.junit.jupiter.api.Test;

/** T10: decisions on CV suggestions never duplicate a skill or a decision. */
class SuggestionDecisionsTest {

  private static final IdGenerator IDS = UUID::randomUUID;

  private static Result<SkillCode> code(String v) {
    return Result.success(new SkillCode(v));
  }

  @Test
  void acceptingAHeldSkillAddsNoSecondEntry() {
    JobSeeker s = Seekers.full();
    s.replaceResume(PersistenceRoundTripTest.resume());
    ResumeId current = s.currentResume().id();
    ProfileSuggestion java = GoneSeekerGuardsTest.suggestion(current, "SKILL", "JAVA");
    ProfileSuggestion sql = GoneSeekerGuardsTest.suggestion(current, "SKILL", "SQL");
    s.receiveSuggestions(current, List.of(java, sql));

    assertThat(
            s.applySuggestionDecisions(
                    List.of(java.fieldId(), sql.fieldId()),
                    Map.of(),
                    List.of(),
                    SuggestionDecisionsTest::code,
                    IDS,
                    T0)
                .isSuccess())
        .isTrue();

    assertThat(s.skillEntries())
        .extracting(e -> e.skillCode().value())
        .containsExactly("JAVA", "SQL");
    assertThat(s.skillEntries().get(1).source()).isEqualTo(SkillSource.FROM_CV);
    assertThat(s.pendingSuggestions()).isEmpty();
  }

  @Test
  void decidingTheSameFieldAgainKeepsOneDecision() {
    JobSeeker s = Seekers.full();
    s.replaceResume(PersistenceRoundTripTest.resume());
    ResumeId current = s.currentResume().id();
    ProfileSuggestion edu = GoneSeekerGuardsTest.suggestion(current, "EDUCATION", "BSc");

    s.receiveSuggestions(current, List.of(edu));
    s.applySuggestionDecisions(
        List.of(edu.fieldId()), Map.of(), List.of(), SuggestionDecisionsTest::code, IDS, T0);
    s.receiveSuggestions(current, List.of(edu));
    s.applySuggestionDecisions(
        List.of(), Map.of(), List.of(edu.fieldId()), SuggestionDecisionsTest::code, IDS, T0);

    assertThat(s.parseDecisions())
        .singleElement()
        .satisfies(d -> assertThat(d.decision()).isEqualTo(ParseDecisionType.REJECTED));
  }

  @Test
  void unknownFieldIsRejectedWithoutChanges() {
    JobSeeker s = Seekers.full();
    s.replaceResume(PersistenceRoundTripTest.resume());
    assertThat(
            s.applySuggestionDecisions(
                    List.of(UUID.randomUUID()),
                    Map.of(),
                    List.of(),
                    SuggestionDecisionsTest::code,
                    IDS,
                    T0)
                .error()
                .code())
        .isEqualTo(JobSeekerProfileErrors.SUGGESTION_NOT_FOUND);
  }

  @Test
  void newSkillIdsAreDistinctAndPresent() {
    SkillEntryId a = SkillEntryId.newId(IDS);
    SkillEntryId b = SkillEntryId.newId(IDS);
    assertThat(a).isNotNull();
    assertThat(a.value()).isNotNull();
    assertThat(a).isNotEqualTo(b);
  }
}
