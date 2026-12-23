package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.BACHELOR;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.SQL;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.WELDING;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.FIRST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.LAST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.T0;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.CorrectedField;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S9 — {@code SeekerProfileReader} (BC-09, BC-13) with the purge guard (SAGA-AD-4 reader
 * part, Saga §2.5 item 4) and {@code JobSeekerAdminReader} (BC-14), both built over the InMemoryBus
 * (K-47 provider rule, plan rule 3).
 */
@Tag("BC-04")
class ProfileReadersAcceptanceTest {

  private static final UUID P = UUID.fromString("00000000-0000-4000-a000-0000000000b1");
  private static final UUID F1 = UUID.fromString("00000000-0000-4000-a000-0000000000f1");
  private static final UUID F2 = UUID.fromString("00000000-0000-4000-a000-0000000000f2");
  private static final UUID F3 = UUID.fromString("00000000-0000-4000-a000-0000000000f3");

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  /** Level 2 seeker (education + JAVA), resume R with 3 suggestions; returns R. */
  private ResumeId givenResumeWithSuggestions(JobSeekerId id) {
    ResumeId r = jsp.givenResume(id, "cv.pdf");
    jsp.parsedResumes.givenFields(
        P,
        List.of(
            new ExtractedField(F1, "SKILL", "sql", SQL, 90, false),
            new ExtractedField(F2, "SKILL", "jav", "SK-JAV", 50, true),
            new ExtractedField(F3, "SKILL", "welding", WELDING, 70, false)));
    assertSuccess(jsp.deliverResumeParsed(id, r, P, 3));
    return r;
  }

  private void decideAll(JobSeekerId id) {
    assertSuccess(
        jsp.bus.send(
            new ApplyParseSuggestionsCommand(
                id, List.of(F1), List.of(new CorrectedField(F2, JAVA)), List.of(F3))));
  }

  private static List<String> components(Class<?> type) {
    return Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName).toList();
  }

  @Test
  @DisplayName(
      "T-BC04-A19 AC-BC04-05 AC-BC04-49 INV-BC04-10 confirmed + pending data and current resume D: findConfirmedProfile has only confirmed data (no suggestions, gender, name or contact) and currentResumeDocumentId = D")
  void confirmedProfile() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);
    givenResumeWithSuggestions(id);
    DocumentId d = jsp.profile(id).currentResume().documentId();

    ConfirmedSeekerProfile profile = jsp.profileReader.findConfirmedProfile(id).orElseThrow();

    assertThat(profile.jobSeekerId()).isEqualTo(id);
    assertThat(profile.accountStatus()).isEqualTo("ACTIVE");
    assertThat(profile.onboardingLevel()).isEqualTo(2);
    assertThat(profile.eligibleForMatching()).isTrue();
    assertThat(profile.visibility()).isEqualTo("PUBLIC");
    assertThat(profile.skills()).extracting(s -> s.skillCode()).containsExactly(JAVA);
    assertThat(profile.education()).extracting(e -> e.educationLevel()).containsExactly(BACHELOR);
    assertThat(profile.currentLocation().governorate()).isEqualTo("RAMALLAH");
    assertThat(profile.currentResumeDocumentId()).isEqualTo(d);
    assertThat(profile.profileRevision()).isNotNegative();
    assertThat(String.valueOf(profile))
        .doesNotContain(FIRST)
        .doesNotContain(LAST)
        .doesNotContain(EMAIL)
        .doesNotContain(MOBILE)
        .doesNotContain("FEMALE")
        .doesNotContain(SQL);
    assertThat(components(ConfirmedSeekerProfile.class))
        .doesNotContain("gender", "firstName", "lastName", "email", "mobile");
  }

  @Test
  @DisplayName(
      "AC-BC04-49 without a CV currentResumeDocumentId is null; an unknown seeker gives an empty Optional and an empty decision list")
  void noResumeAndUnknown() {
    JobSeekerId id = jsp.givenActiveSeeker();
    JobSeekerId unknown = new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-00000000f404"));

    assertThat(jsp.profileReader.findConfirmedProfile(id).orElseThrow().currentResumeDocumentId())
        .isNull();
    assertThat(jsp.profileReader.findConfirmedProfile(unknown)).isEmpty();
    assertThat(jsp.profileReader.findParseDecisions(unknown, P)).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-32 a PRIVATE Level 2 seeker keeps eligibleForMatching=true in SeekerProfileReader (recommendations continue)")
  void privateStaysEligible() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);

    assertSuccess(jsp.bus.send(new ChangeProfileVisibilityCommand(id, ProfileVisibility.PRIVATE)));

    ConfirmedSeekerProfile profile = jsp.profileReader.findConfirmedProfile(id).orElseThrow();
    assertThat(profile.visibility()).isEqualTo("PRIVATE");
    assertThat(profile.eligibleForMatching()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC04-32 profileRevision advances with every change of the seeker (stale-read detection by BC-09)")
  void revisionAdvances() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);
    long before = jsp.profileReader.findConfirmedProfile(id).orElseThrow().profileRevision();

    assertSuccess(jsp.bus.send(new ChangeProfileVisibilityCommand(id, ProfileVisibility.PRIVATE)));

    assertThat(jsp.profileReader.findConfirmedProfile(id).orElseThrow().profileRevision())
        .isGreaterThan(before);
  }

  @Test
  @DisplayName(
      "T-BC04-A23 AC-BC04-48 decisions recorded for resume R: findParseDecisions(id, R) → 3 ParseDecisionDto with decision and corrected value; (id, other resume) → empty list")
  void parseDecisions() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r = givenResumeWithSuggestions(id);
    decideAll(id);

    assertThat(jsp.profileReader.findParseDecisions(id, r.value()))
        .containsExactlyInAnyOrder(
            new ParseDecisionDto(F1, "ACCEPTED", null),
            new ParseDecisionDto(F2, "CORRECTED", JAVA),
            new ParseDecisionDto(F3, "REJECTED", null));
    assertThat(
            jsp.profileReader.findParseDecisions(
                id, UUID.fromString("00000000-0000-4000-a000-00000000aaaa")))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A34 AC-BC04-56 seeker with confirmed data, a current resume and decisions: readers return data before the deletion request; nothing after the request and nothing after DELETED")
  void purgeGuard() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);
    ResumeId r = givenResumeWithSuggestions(id);
    decideAll(id);
    assertThat(jsp.profileReader.findConfirmedProfile(id)).isPresent();
    assertThat(jsp.profileReader.findParseDecisions(id, r.value())).hasSize(3);

    assertSuccess(jsp.requestDeletion(id));

    assertThat(jsp.profileReader.findConfirmedProfile(id)).isEmpty();
    assertThat(jsp.profileReader.findParseDecisions(id, r.value())).isEmpty();

    assertSuccess(jsp.deliverStart(jsp.ownDeletionRequested(id)));
    jsp.givenAcks(id, org.jobsite.jobseekerprofile.contracts.events.PurgeContext.values());
    assertSuccess(jsp.deliverMarkDeleted(jsp.ownDeletionCompleted(id)));

    assertThat(jsp.profileReader.findConfirmedProfile(id)).isEmpty();
    assertThat(jsp.profileReader.findParseDecisions(id, r.value())).isEmpty();
  }

  @Test
  @DisplayName(
      "package §9.3 JobSeekerAdminReader.findAccount returns the account summary; search filters by status and pages")
  void adminReader() {
    JobSeekerId a = jsp.givenActiveSeeker("a@example.ps", "+970599000001");
    jsp.givenActiveSeeker("b@example.ps", "+970599000002");
    jsp.givenRegistered("c@example.ps", "+970599000003");

    JobSeekerAccountSummary summary = jsp.adminReader.findAccount(a).orElseThrow();
    assertThat(summary.jobSeekerId()).isEqualTo(a);
    assertThat(summary.firstName()).isEqualTo(FIRST);
    assertThat(summary.lastName()).isEqualTo(LAST);
    assertThat(summary.accountStatus()).isEqualTo("ACTIVE");
    assertThat(summary.onboardingLevel()).isEqualTo(1);
    assertThat(summary.registeredAt()).isEqualTo(T0);

    Page<JobSeekerAccountSummary> active = jsp.adminReader.search("ACTIVE", 0, 1);
    assertThat(active.totalItems()).isEqualTo(2);
    assertThat(active.items()).hasSize(1);
    assertThat(jsp.adminReader.search("PENDING_ACTIVATION", 0, 10).totalItems()).isEqualTo(1);
    assertThat(
            jsp.adminReader.findAccount(
                new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-00000000f404"))))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "CX-05 JobSeekerAdminReader.search requires page ≥ 0 and 1 ≤ size ≤ 100, else IllegalArgumentException")
  void adminSearchPreconditions() {
    assertThatThrownBy(() -> jsp.adminReader.search(null, -1, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> jsp.adminReader.search(null, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> jsp.adminReader.search(null, 0, 101))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
