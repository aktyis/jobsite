package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.domain.model.Seekers.T0;

import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.junit.jupiter.api.Test;

/** T2: the snapshot/restore pair that every repository load and save goes through. */
class PersistenceRoundTripTest {

  static Resume resume() {
    return new Resume(
        new ResumeId(UUID.randomUUID()),
        new DocumentId(UUID.randomUUID()),
        ResumeFileType.PDF,
        T0,
        false);
  }

  @Test
  void fullSeekerSurvivesSnapshotAndRestore() {
    JobSeeker s = Seekers.full();
    s.replaceResume(resume());
    s.deactivate("moving abroad", false, true, T0);

    JobSeeker.Snapshot before = s.snapshot();
    JobSeeker loaded = JobSeeker.restore(before, 7);

    assertThat(loaded.snapshot()).isEqualTo(before);
    assertThat(loaded.version()).isEqualTo(7);
    assertThat(loaded.revision()).isEqualTo(7);
    assertThat(loaded.preferences()).isEqualTo(s.preferences());
    assertThat(loaded.preferences().isEmpty()).isFalse();
    assertThat(loaded.resumes()).hasSize(1).isEqualTo(s.resumes());
    assertThat(loaded.currentResume()).isNotNull();
    assertThat(loaded.deactivation()).isEqualTo(s.deactivation());
  }

  @Test
  void deactivationKeepsReasonAuthorAndTimeUntilThePurge() {
    JobSeeker s = Seekers.full();
    s.deactivate("abuse report", true, true, T0);

    assertThat(s.deactivation()).isEqualTo(new DeactivationInfo("abuse report", true, T0));

    s.reactivate(true);
    s.deactivate("  quiet period  ", false, true, T0.plusSeconds(1));
    assertThat(s.deactivation())
        .isEqualTo(new DeactivationInfo("quiet period", false, T0.plusSeconds(1)));
    s.requestDeletion(true);
    assertThat(s.deactivation()).isNotNull();
    s.markDeleted(T0.plusSeconds(2));
    assertThat(s.deactivation()).isNull();
  }

  @Test
  void restoredSeekerWithoutPreferencesHasEmptyPreferences() {
    JobSeeker.Snapshot x = Seekers.active().snapshot();
    JobSeeker.Snapshot noPrefs =
        new JobSeeker.Snapshot(
            x.id(),
            x.accountStatus(),
            x.name(),
            x.contact(),
            x.gender(),
            x.preferredLanguage(),
            x.onboardingLevel(),
            x.registeredAt(),
            x.educationEntries(),
            x.experienceEntries(),
            x.skillEntries(),
            x.trainingEntries(),
            x.recentSalary(),
            x.currentAddress(),
            x.permanentAddress(),
            x.socialLinks(),
            x.bio(),
            x.personalStatement(),
            null,
            x.visibility(),
            x.behaviorConsent(),
            x.publicProfileLink(),
            x.publicFields(),
            x.resumes(),
            x.pendingSuggestions(),
            x.parseDecisions(),
            x.parseFailed(),
            x.supplementaryDocuments(),
            x.deactivation(),
            x.nudgesDismissedAt(),
            x.deletedAt());
    assertThat(JobSeeker.restore(noPrefs, 1).preferences()).isEqualTo(JobPreference.empty());
  }
}
