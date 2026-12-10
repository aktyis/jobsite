package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.FIRST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.LAST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.io.ByteArrayInputStream;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.ReactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1/S7 — event contract hygiene (AC-BC04-05, -47, -51; NFR-39, XR-22/23, R16, G-XQ-01):
 * every §8.1 payload and {@code SeekerDataPurged} uses kernel typed ids, lives in {@code
 * contracts.events}, is keyed by the job seeker and carries no name, email, mobile, gender or CV
 * text — checked both on the record shapes and on the events a full seeker journey publishes.
 */
@Tag("BC-04")
class EventContractsAcceptanceTest {

  private static final List<Class<? extends IntegrationEvent>> EVENTS =
      List.of(
          JobSeekerRegistered.class,
          OnboardingLevelCompleted.class,
          ResumeUploaded.class,
          ProfileUpdated.class,
          ParsedInformationCorrected.class,
          JobPreferencesChanged.class,
          ProfileVisibilityChanged.class,
          AccountDeletionRequested.class,
          JobSeekerDeactivated.class,
          BehaviorConsentChanged.class,
          JobSeekerReactivated.class,
          AccountDeletionCompleted.class,
          SeekerDataPurged.class);

  private static final Set<String> DENYLIST =
      Set.of(
          "name",
          "firstname",
          "lastname",
          "fullname",
          "email",
          "mobile",
          "phone",
          "gender",
          "password",
          "rawvalue",
          "text",
          "cvtext",
          "bio",
          "personalstatement");

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  @Test
  @DisplayName(
      "AC-BC04-51 AC-BC04-05 every §8.1 payload is a record in contracts.events whose first component is the kernel JobSeekerId and no component is a name, contact, gender or CV text")
  void payloadShapes() {
    for (Class<? extends IntegrationEvent> type : EVENTS) {
      assertThat(type.isRecord()).as("%s is a record", type).isTrue();
      assertThat(type.getPackageName()).isEqualTo("org.jobsite.jobseekerprofile.contracts.events");
      RecordComponent[] components = type.getRecordComponents();
      assertThat(components[0].getType())
          .as("%s first component", type)
          .isEqualTo(JobSeekerId.class);
      assertThat(Arrays.stream(components).map(c -> c.getName().toLowerCase(Locale.ROOT)))
          .as("%s components", type)
          .noneMatch(DENYLIST::contains);
    }
  }

  @Test
  @DisplayName(
      "AC-BC04-47 AC-BC04-51 every BC-04 event declares aggregateType JobSeeker and aggregateId() = jobSeekerId; SeekerDataPurged and PurgeContext exist once in contracts.events")
  void aggregateKeys() {
    JobSeekerId id = new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-00000000c0de"));
    for (Class<? extends IntegrationEvent> type : EVENTS) {
      IntegrationEventType annotation = type.getAnnotation(IntegrationEventType.class);
      assertThat(annotation).as("%s annotated", type).isNotNull();
      assertThat(annotation.aggregateType()).as("%s aggregateType", type).isEqualTo("JobSeeker");
    }
    assertThat(new SeekerDataPurged(id, PurgeContext.IAM, Instant.EPOCH).aggregateId())
        .isEqualTo(id.value().toString());
    assertThat(new AccountDeletionCompleted(id, Instant.EPOCH, Instant.EPOCH).aggregateId())
        .isEqualTo(id.value().toString());
    assertThat(PurgeContext.class.getPackageName())
        .isEqualTo("org.jobsite.jobseekerprofile.contracts.events");
  }

  @Test
  @DisplayName(
      "AC-BC04-51 AC-BC04-05 NFR-39 a full journey (register, activate, Level 2, CV, visibility, consent, documents, deactivate, reactivate, delete) publishes no event whose content contains the seeker's name, email, mobile or gender")
  void journeyPublishesNoPersonalData() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenLevel2Minimum(id);
    assertSuccess(jsp.complete(id, OnboardingLevel.LEVEL_2));
    jsp.givenSection(id, ProfileSection.PERSONAL, Sections.personal(FIRST, LAST));
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(JAVA));
    jsp.givenResume(id, "cv-" + LAST + ".pdf");
    assertSuccess(jsp.bus.send(new ChangeProfileVisibilityCommand(id, ProfileVisibility.PRIVATE)));
    assertSuccess(jsp.bus.send(new ChangeBehaviorConsentCommand(id, true)));
    assertSuccess(
        jsp.bus.send(
            new AddSupplementaryDocumentCommand(
                id, "cert", "application/pdf", 10, new ByteArrayInputStream(new byte[10]))));
    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(id, "break", false, true)));
    assertSuccess(jsp.bus.send(new ReactivateJobSeekerCommand(id, false)));
    jsp.givenDeleted(id);

    assertThat(jsp.events.events()).isNotEmpty();
    assertThat(jsp.events.events())
        .allSatisfy(e ->
            assertThat(String.valueOf(e))
                .doesNotContain(FIRST)
                .doesNotContain(LAST)
                .doesNotContain(EMAIL)
                .doesNotContain(MOBILE)
                .doesNotContain("FEMALE"));
  }
}
