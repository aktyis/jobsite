package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.domain.model.Seekers.T0;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** T3: no parse result, link change or flag can touch a seeker whose deletion is underway. */
class GoneSeekerGuardsTest {

  static ProfileSuggestion suggestion(ResumeId resume, String section, String value) {
    return new ProfileSuggestion(
        UUID.randomUUID(), resume, UUID.randomUUID(), section, value, value, 90, false);
  }

  /** An ACTIVE seeker with a current resume and one pending suggestion. */
  static JobSeeker withResume() {
    JobSeeker s = Seekers.full();
    s.replaceResume(PersistenceRoundTripTest.resume());
    ResumeId current = s.currentResume().id();
    s.receiveSuggestions(current, List.of(suggestion(current, "EDUCATION", "BSc")));
    return s;
  }

  static JobSeeker gone(AccountStatus status, JobSeeker s) {
    s.requestDeletion(true);
    if (status == AccountStatus.DELETED) {
      s.markDeleted(T0);
    }
    return s;
  }

  @Test
  void activeSeekerAcceptsResultsForTheCurrentResumeOnly() {
    JobSeeker s = withResume();
    ResumeId current = s.currentResume().id();
    ResumeId stale = new ResumeId(UUID.randomUUID());

    assertThat(s.receiveSuggestions(stale, List.of(suggestion(stale, "SKILL", "JAVA")))).isFalse();
    assertThat(s.pendingSuggestions()).hasSize(1);
    assertThat(s.markParseFailed(stale)).isFalse();
    assertThat(s.parseFailed()).isFalse();

    assertThat(s.markParseFailed(current)).isTrue();
    assertThat(s.parseFailed()).isTrue();
    assertThat(s.receiveSuggestions(current, List.of())).isTrue();
    assertThat(s.parseFailed()).isFalse();
    assertThat(s.pendingSuggestions()).isEmpty();
  }

  @Test
  void deletionRequestedSeekerIgnoresParseResults() {
    JobSeeker s = withResume();
    ResumeId current = s.currentResume().id();
    s.requestDeletion(true);
    long revision = s.revision();

    assertThat(s.acceptsParseResultFor(current)).isFalse();
    assertThat(s.receiveSuggestions(current, List.of())).isFalse();
    assertThat(s.markParseFailed(current)).isFalse();
    assertThat(s.pendingSuggestions()).hasSize(1);
    assertThat(s.parseFailed()).isFalse();
    assertThat(s.revision()).isEqualTo(revision);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountStatus.class,
      names = {"DELETION_REQUESTED", "DELETED"})
  void decisionsAndLinkChangesAreRefused(AccountStatus status) {
    JobSeeker s = gone(status, withResume());
    UUID field = UUID.randomUUID();

    Result<Void> decide =
        s.applySuggestionDecisions(
            List.of(field), Map.of(), List.of(), v -> Result.success(new SkillCode(v)), null, T0);
    assertThat(decide.error().code()).isEqualTo(JobSeekerProfileErrors.INVALID_TRANSITION);
    assertThat(s.disablePublicLink().error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_TRANSITION);
  }

  @Test
  void deletedSeekerIsNeverFlagged() {
    JobSeeker s = gone(AccountStatus.DELETED, Seekers.full());
    long revision = s.revision();
    assertThat(s.flagRetiredSkills(Set.of(new SkillCode("JAVA")))).isFalse();
    assertThat(s.revision()).isEqualTo(revision);
  }

  @Test
  void deletionRequestedSeekerKeepsFlaggingItsHeldSkills() {
    JobSeeker s = gone(AccountStatus.DELETION_REQUESTED, Seekers.full());
    assertThat(s.flagRetiredSkills(Set.of(new SkillCode("JAVA")))).isTrue();
    assertThat(s.skillEntries().get(0).retiredFlag()).isTrue();
  }
}
