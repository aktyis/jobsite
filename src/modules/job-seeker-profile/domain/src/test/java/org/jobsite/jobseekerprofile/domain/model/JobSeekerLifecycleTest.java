package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.domain.model.Seekers.T0;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class JobSeekerLifecycleTest {

  /** Every write a seeker or admin can make, as one call each. */
  private static final List<Function<JobSeeker, Result<?>>> WRITES =
      List.of(
          s -> s.changePersonal(new PersonName("A", "B"), Gender.MALE, Language.AR),
          s -> s.replaceEducation(Seekers.education()),
          s -> s.replaceSkills(Seekers.skills()),
          s -> s.changeAddresses(Seekers.address(), null),
          s -> s.setPreferences(JobPreference.empty()),
          s -> s.completeLevel(OnboardingLevel.LEVEL_2),
          s -> s.changeVisibility(ProfileVisibility.PRIVATE),
          s -> s.enablePublicLink("t", Set.of(PublicField.NAME), T0),
          s -> s.changeBehaviorConsent(true, T0),
          s -> s.dismissNudges(T0),
          s ->
              s.addSupplementaryDocument(
                  new SupplementaryDocument(new DocumentId(UUID.randomUUID()), "Doc", T0)),
          s -> s.deactivate(null, false, true, T0),
          s -> s.reactivate(true),
          s -> s.requestDeletion(true));

  private static JobSeeker inState(AccountStatus status) {
    JobSeeker s = Seekers.full();
    s.requestDeletion(true);
    if (status == AccountStatus.DELETED) {
      s.markDeleted(T0);
    }
    return s;
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountStatus.class,
      names = {"DELETION_REQUESTED", "DELETED"})
  void everyWriteIsRejectedOnceDeletionIsUnderway(AccountStatus status) {
    for (Function<JobSeeker, Result<?>> write : WRITES) {
      JobSeeker s = inState(status);
      long revision = s.revision();
      Result<?> r = write.apply(s);
      assertThat(r.isFailure()).as("write accepted in %s", status).isTrue();
      assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.INVALID_TRANSITION);
      assertThat(s.accountStatus()).isEqualTo(status);
      assertThat(s.revision()).isEqualTo(revision);
    }
  }

  @Test
  void requestDeletionNeedsConfirmationAndRemovesThePublicLink() {
    JobSeeker s = Seekers.full();
    assertThat(s.requestDeletion(false).error().code())
        .isEqualTo(JobSeekerProfileErrors.NOT_CONFIRMED);
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(s.requestDeletion(true).isSuccess()).isTrue();
    assertThat(s.publicProfileLink()).isNull();
    assertThat(s.publicPageVisible()).isFalse();
  }

  @Test
  void deactivatedSeekerMayRequestDeletion() {
    JobSeeker s = Seekers.active();
    s.deactivate("moving abroad", false, true, T0);
    assertThat(s.requestDeletion(true).isSuccess()).isTrue();
  }

  @Test
  void purgeRemovesEveryPersonalFieldAndKeepsTheLanguage() {
    JobSeeker s = Seekers.full();
    s.requestDeletion(true);
    Result<Boolean> r = s.markDeleted(T0.plus(Duration.ofDays(1)));

    assertThat(r.value()).isTrue();
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.DELETED);
    assertThat(s.deletedAt()).isEqualTo(T0.plus(Duration.ofDays(1)));
    assertThat(s.name()).isNull();
    assertThat(s.contact()).isNull();
    assertThat(s.gender()).isNull();
    assertThat(s.educationEntries()).isEmpty();
    assertThat(s.experienceEntries()).isEmpty();
    assertThat(s.skillEntries()).isEmpty();
    assertThat(s.trainingEntries()).isEmpty();
    assertThat(s.recentSalary()).isNull();
    assertThat(s.currentAddress()).isNull();
    assertThat(s.permanentAddress()).isNull();
    assertThat(s.socialLinks()).isEmpty();
    assertThat(s.bio()).isNull();
    assertThat(s.personalStatement()).isNull();
    assertThat(s.preferences().isEmpty()).isTrue();
    assertThat(s.behaviorConsent().given()).isFalse();
    assertThat(s.publicProfileLink()).isNull();
    assertThat(s.publicFields()).isEmpty();
    assertThat(s.resumes()).isEmpty();
    assertThat(s.pendingSuggestions()).isEmpty();
    assertThat(s.parseDecisions()).isEmpty();
    assertThat(s.parseFailed()).isFalse();
    assertThat(s.supplementaryDocuments()).isEmpty();
    assertThat(s.deactivation()).isNull();
    assertThat(s.nudgesDismissedAt()).isNull();
    assertThat(s.preferredLanguage()).isEqualTo(Language.EN);
    assertThat(s.visibleToEmployers()).isFalse();
  }

  @Test
  void deletedHappensOnce() {
    JobSeeker s = Seekers.full();
    s.requestDeletion(true);
    s.markDeleted(T0);
    long revision = s.revision();

    Result<Boolean> again = s.markDeleted(T0.plus(Duration.ofDays(2)));

    assertThat(again.isSuccess()).isTrue();
    assertThat(again.value()).isFalse();
    assertThat(s.deletedAt()).isEqualTo(T0);
    assertThat(s.revision()).isEqualTo(revision);
  }

  @Test
  void onlyARequestedDeletionCanBeCompleted() {
    JobSeeker s = Seekers.active();
    assertThat(s.markDeleted(T0).error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_TRANSITION);
    assertThat(s.name()).isNotNull();
  }

  @Test
  void exportAllowedUntilTheDataIsGone() {
    JobSeeker s = Seekers.full();
    assertThat(s.checkExportable().isSuccess()).isTrue();
    s.requestDeletion(true);
    assertThat(s.checkExportable().isSuccess()).isTrue();
    s.markDeleted(T0);
    assertThat(s.checkExportable().isFailure()).isTrue();
    assertThat(Seekers.registered().checkExportable().isFailure()).isTrue();
  }

  @Test
  void adminDeactivationCannotBeUndoneBySelf() {
    JobSeeker s = Seekers.active();
    assertThat(s.deactivate(null, true, true, T0).error().code())
        .isEqualTo(JobSeekerProfileErrors.REASON_REQUIRED);
    s.deactivate("abuse", true, true, T0);
    assertThat(s.reactivate(false).error().code())
        .isEqualTo(JobSeekerProfileErrors.ADMIN_DEACTIVATED);
    assertThat(s.reactivate(true).isSuccess()).isTrue();
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(s.deactivation()).isNull();
  }

  @Test
  void activationHappensOnce() {
    JobSeeker s = Seekers.registered();
    assertThat(s.activate()).isTrue();
    assertThat(s.activate()).isFalse();
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
  }
}
