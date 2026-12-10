package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.FIRST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.LAST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.T0;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.DisablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.PublicProfileLinkDto;
import org.jobsite.jobseekerprofile.application.query.EmployerFacingProfileDto;
import org.jobsite.jobseekerprofile.application.query.GetCandidateProfileQuery;
import org.jobsite.jobseekerprofile.application.query.GetPublicProfileQuery;
import org.jobsite.jobseekerprofile.application.query.PublicProfileDto;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — visibility, public link + QR payload, behavior consent and the employer-facing read
 * (US-15, US-17, Q-GAP-08, G-XQ-33; INV-BC04-05, -06, -07, -16, -19).
 */
@Tag("BC-04")
class PrivacySettingsAcceptanceTest {

  private static final Actor RECRUITER =
      TestActors.employerRecruiter(
          new UserAccountId(UUID.fromString("00000000-0000-4000-a000-0000000e0e01")));
  private static final Actor OWNER =
      TestActors.employerOwner(
          new UserAccountId(UUID.fromString("00000000-0000-4000-a000-0000000e0e02")));

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private JobSeekerId seekerWithSkills() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(JAVA));
    jsp.givenSection(id, ProfileSection.EDUCATION, Sections.education("Birzeit University"));
    jsp.events.clear();
    return id;
  }

  private Result<Void> visibility(JobSeekerId id, ProfileVisibility v) {
    return jsp.bus.send(new ChangeProfileVisibilityCommand(id, v));
  }

  private Result<PublicProfileLinkDto> enableLink(JobSeekerId id, PublicField... fields) {
    return jsp.bus.send(new EnablePublicProfileLinkCommand(id, Set.of(fields)));
  }

  private Result<PublicProfileDto> publicProfile(String token) {
    return jsp.bus.ask(new GetPublicProfileQuery(token));
  }

  private Result<EmployerFacingProfileDto> candidate(JobSeekerId id, Actor actor) {
    return jsp.bus.ask(new GetCandidateProfileQuery(id, actor));
  }

  private static List<String> componentNames(Object dto) {
    RecordComponent[] components = dto.getClass().getRecordComponents();
    assertThat(components).as("%s is a record", dto.getClass()).isNotNull();
    return Arrays.stream(components).map(RecordComponent::getName).toList();
  }

  @Test
  @DisplayName(
      "T-BC04-A17 AC-BC04-31 INV-BC04-05 an ACTIVE PUBLIC seeker with a public link switches to PRIVATE: #7 PRIVATE, the link is removed and its token no longer resolves")
  void toPrivate() {
    JobSeekerId id = seekerWithSkills();
    String token = assertSuccess(enableLink(id, PublicField.NAME)).token();

    assertSuccess(visibility(id, ProfileVisibility.PRIVATE));

    assertThat(jsp.events.events()).containsExactly(new ProfileVisibilityChanged(id, "PRIVATE"));
    assertThat(jsp.profile(id).visibility()).isEqualTo(ProfileVisibility.PRIVATE);
    assertThat(jsp.profile(id).publicLinkActive()).isFalse();
    assertFailure(publicProfile(token), Codes.PUBLIC_LINK_NOT_FOUND, ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "AC-BC04-31 after switching to PRIVATE the employer-facing read answers _PROFILE_NOT_VISIBLE")
  void privateHiddenFromEmployers() {
    JobSeekerId id = seekerWithSkills();
    assertSuccess(candidate(id, RECRUITER));

    assertSuccess(visibility(id, ProfileVisibility.PRIVATE));

    assertFailure(candidate(id, RECRUITER), Codes.PROFILE_NOT_VISIBLE, ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "AC-BC04-30 an ACTIVE seeker switches PUBLIC → PRIVATE → PUBLIC, one #7 per change; setting the current value again publishes nothing")
  void toggle() {
    JobSeekerId id = seekerWithSkills();

    assertSuccess(visibility(id, ProfileVisibility.PUBLIC));
    assertSuccess(visibility(id, ProfileVisibility.PRIVATE));
    assertSuccess(visibility(id, ProfileVisibility.PRIVATE));
    assertSuccess(visibility(id, ProfileVisibility.PUBLIC));

    assertThat(jsp.events.events())
        .containsExactly(
            new ProfileVisibilityChanged(id, "PRIVATE"),
            new ProfileVisibilityChanged(id, "PUBLIC"));
  }

  @Test
  @DisplayName(
      "package §10 ChangeProfileVisibility on a seeker that is not ACTIVE (DEACTIVATED) → _INVALID_TRANSITION (INVALID_STATE), no event")
  void visibilityNeedsActive() {
    JobSeekerId id = seekerWithSkills();
    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(id, "break", false, true)));
    jsp.events.clear();

    assertFailure(
        visibility(id, ProfileVisibility.PRIVATE),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-37 Q-BC04-PL-13 enabling the public link while PUBLIC returns token, url = <base>/public-profiles/<token> and qrPayload = url; no event is published for the link")
  void enableLink() {
    JobSeekerId id = seekerWithSkills();

    PublicProfileLinkDto link = assertSuccess(enableLink(id, PublicField.NAME, PublicField.SKILLS));

    assertThat(link.token()).isEqualTo("token-1");
    assertThat(String.valueOf(link.url()))
        .isEqualTo("https://jobsite.example/public-profiles/token-1");
    assertThat(String.valueOf(link.qrPayload())).isEqualTo(String.valueOf(link.url()));
    assertThat(jsp.profile(id).publicLinkActive()).isTrue();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-37 INV-BC04-05 enabling the link while PRIVATE → _PUBLIC_LINK_REQUIRES_PUBLIC (INVALID_STATE); no link exists")
  void linkRequiresPublic() {
    JobSeekerId id = seekerWithSkills();
    assertSuccess(visibility(id, ProfileVisibility.PRIVATE));

    assertFailure(
        enableLink(id, PublicField.NAME),
        Codes.PUBLIC_LINK_REQUIRES_PUBLIC,
        ErrorKind.INVALID_STATE);
    assertThat(jsp.profile(id).publicLinkActive()).isFalse();
  }

  @Test
  @DisplayName(
      "package §10 EnablePublicProfileLink by a PENDING_ACTIVATION seeker → _NOT_ACTIVATED")
  void linkNeedsActivation() {
    JobSeekerId id = jsp.givenRegistered(EMAIL, MOBILE);

    assertFailure(enableLink(id, PublicField.NAME), Codes.NOT_ACTIVATED);
  }

  @Test
  @DisplayName(
      "AC-BC04-38 INV-BC04-06 the public page shows only the chosen fields (NAME, SKILLS): no email, mobile or education; gender is not even a field of the view")
  void publicPageFields() {
    JobSeekerId id = seekerWithSkills();
    String token = assertSuccess(enableLink(id, PublicField.NAME, PublicField.SKILLS)).token();

    PublicProfileDto page = assertSuccess(publicProfile(token));

    assertThat(page.firstName()).isEqualTo(FIRST);
    assertThat(page.lastName()).isEqualTo(LAST);
    assertThat(page.skills()).extracting(s -> s.skillCode()).containsExactly(JAVA);
    assertThat(page.email()).isNull();
    assertThat(page.mobile()).isNull();
    assertThat(page.education()).isNullOrEmpty();
    assertThat(componentNames(page)).doesNotContain("gender");
  }

  @Test
  @DisplayName(
      "AC-BC04-38 INV-BC04-06 email and mobile appear on the public page only when explicitly listed")
  void contactOptIn() {
    JobSeekerId id = seekerWithSkills();
    String token =
        assertSuccess(enableLink(id, PublicField.NAME, PublicField.EMAIL, PublicField.MOBILE))
            .token();

    PublicProfileDto page = assertSuccess(publicProfile(token));

    assertThat(page.email()).isEqualTo(EMAIL);
    assertThat(page.mobile()).isEqualTo(MOBILE);
  }

  @Test
  @DisplayName(
      "AC-BC04-39 INV-BC04-05 turning the link off makes the old token 404; a new enable creates a new token and the old one stays 404")
  void disableAndReEnable() {
    JobSeekerId id = seekerWithSkills();
    String first = assertSuccess(enableLink(id, PublicField.NAME)).token();

    assertSuccess(jsp.bus.send(new DisablePublicProfileLinkCommand(id)));
    assertFailure(publicProfile(first), Codes.PUBLIC_LINK_NOT_FOUND);

    String second = assertSuccess(enableLink(id, PublicField.NAME)).token();
    assertThat(second).isNotEqualTo(first);
    assertSuccess(publicProfile(second));
    assertFailure(publicProfile(first), Codes.PUBLIC_LINK_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "INV-BC04-07 a DEACTIVATED seeker's public link resolves to _PUBLIC_LINK_NOT_FOUND, whatever the visibility")
  void deactivatedLinkHidden() {
    JobSeekerId id = seekerWithSkills();
    String token = assertSuccess(enableLink(id, PublicField.NAME)).token();

    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(id, "break", false, true)));

    assertFailure(publicProfile(token), Codes.PUBLIC_LINK_NOT_FOUND);
    assertFailure(publicProfile("no-such-token"), Codes.PUBLIC_LINK_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC04-A26 AC-BC04-50 INV-BC04-19 employer read of a PUBLIC+ACTIVE seeker as EMPLOYER_RECRUITER / EMPLOYER_OWNER: fieldVisibility fields only (default: no email, no mobile), never gender")
  void candidateProfileVisible() {
    JobSeekerId id = seekerWithSkills();

    EmployerFacingProfileDto view = assertSuccess(candidate(id, RECRUITER));

    assertThat(view.jobSeekerId()).isEqualTo(id);
    assertThat(view.firstName()).isEqualTo(FIRST);
    assertThat(view.skills()).extracting(s -> s.skillCode()).containsExactly(JAVA);
    assertThat(view.education())
        .extracting(e -> e.institution())
        .containsExactly("Birzeit University");
    assertThat(view.email()).isNull();
    assertThat(view.mobile()).isNull();
    assertThat(componentNames(view)).doesNotContain("gender");
    assertSuccess(candidate(id, OWNER));
  }

  @Test
  @DisplayName(
      "AC-BC04-50 INV-BC04-06 the employer read applies the same fieldVisibility as the public page (NAME only → no skills, no education)")
  void candidateProfileUsesFieldVisibility() {
    JobSeekerId id = seekerWithSkills();
    assertSuccess(enableLink(id, PublicField.NAME));

    EmployerFacingProfileDto view = assertSuccess(candidate(id, RECRUITER));

    assertThat(view.firstName()).isEqualTo(FIRST);
    assertThat(view.skills()).isNullOrEmpty();
    assertThat(view.education()).isNullOrEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A26 AC-BC04-50 a PRIVATE seeker, an unknown id and a DEACTIVATED seeker all answer _PROFILE_NOT_VISIBLE (NOT_FOUND), indistinguishable")
  void candidateProfileHidden() {
    JobSeekerId privateSeeker = seekerWithSkills();
    assertSuccess(visibility(privateSeeker, ProfileVisibility.PRIVATE));
    JobSeekerId deactivated = jsp.givenActiveSeeker("d@example.ps", "+970599000444");
    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(deactivated, "x", false, true)));
    JobSeekerId unknown = new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-00000000f404"));

    assertFailure(
        candidate(privateSeeker, RECRUITER), Codes.PROFILE_NOT_VISIBLE, ErrorKind.NOT_FOUND);
    assertFailure(candidate(unknown, RECRUITER), Codes.PROFILE_NOT_VISIBLE, ErrorKind.NOT_FOUND);
    assertFailure(
        candidate(deactivated, RECRUITER), Codes.PROFILE_NOT_VISIBLE, ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "AC-BC04-43 INV-BC04-16 behavior consent defaults to false; each change publishes #47 with consentGiven and changedAt; repeating the current value publishes nothing")
  void behaviorConsent() {
    JobSeekerId id = seekerWithSkills();
    assertThat(jsp.profile(id).behaviorConsentGiven()).isFalse();

    assertSuccess(jsp.bus.send(new ChangeBehaviorConsentCommand(id, false)));
    assertSuccess(jsp.bus.send(new ChangeBehaviorConsentCommand(id, true)));
    jsp.clock.advance(Duration.ofMinutes(5));
    assertSuccess(jsp.bus.send(new ChangeBehaviorConsentCommand(id, true)));
    assertSuccess(jsp.bus.send(new ChangeBehaviorConsentCommand(id, false)));

    assertThat(jsp.events.events())
        .containsExactly(
            new BehaviorConsentChanged(id, true, T0),
            new BehaviorConsentChanged(id, false, T0.plus(Duration.ofMinutes(5))));
    assertThat(jsp.profile(id).behaviorConsentGiven()).isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC04-24 every section is editable through EditProfileSection, including PERSONAL (name) — #4[PERSONAL] — next to the preferences and visibility commands")
  void personalSectionEditable() {
    JobSeekerId id = seekerWithSkills();

    jsp.givenSection(id, ProfileSection.PERSONAL, Sections.personal("Leena", "Haddad-Saleh"));

    assertThat(jsp.profile(id).firstName()).isEqualTo("Leena");
    assertThat(jsp.profile(id).lastName()).isEqualTo("Haddad-Saleh");
    assertThat(jsp.events.events()).containsExactly(new ProfileUpdated(id, List.of("PERSONAL")));
    assertThat(ProfileSection.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder(
            "PERSONAL",
            "EDUCATION",
            "EXPERIENCE",
            "SKILLS",
            "TRAINING",
            "RECENT_SALARY",
            "ADDRESSES",
            "SOCIAL_AND_BIO");
  }
}
