package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.SQL;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.WELDING;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.CorrectedField;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4 — ResumeIntake BC-04 steps 3a, 3b, 4 (US-11, US-10 AC4; INV-BC04-04; G-XQ-05: #10
 * carries IDs and counts only, the fields come from {@code ParsedResumeSource}; Q-BC04-PL-06).
 */
@Tag("BC-04")
class ParseSuggestionsAcceptanceTest {

  private static final UUID P = UUID.fromString("00000000-0000-4000-a000-0000000000b1");
  private static final UUID P2 = UUID.fromString("00000000-0000-4000-a000-0000000000b2");
  private static final UUID F1 = UUID.fromString("00000000-0000-4000-a000-0000000000f1");
  private static final UUID F2 = UUID.fromString("00000000-0000-4000-a000-0000000000f2");
  private static final UUID F3 = UUID.fromString("00000000-0000-4000-a000-0000000000f3");

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private List<ExtractedField> threeSkillFields() {
    return List.of(
        new ExtractedField(F1, "SKILL", "sql", SQL, 92, false),
        new ExtractedField(F2, "SKILL", "jav", "SK-JAV", 55, true),
        new ExtractedField(F3, "SKILL", "welding", WELDING, 70, false));
  }

  private Result<Void> decide(
      JobSeekerId id, List<UUID> accepted, List<CorrectedField> corrected, List<UUID> rejected) {
    return jsp.bus.send(new ApplyParseSuggestionsCommand(id, accepted, corrected, rejected));
  }

  /** Active seeker, current resume, 3 pending suggestions from parsed resume P. */
  private JobSeekerId seekerWithSuggestions() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r = jsp.givenResume(id, "cv.pdf");
    jsp.parsedResumes.givenFields(P, threeSkillFields());
    assertSuccess(jsp.deliverResumeParsed(id, r, P, 3));
    jsp.events.clear();
    return id;
  }

  @Test
  @DisplayName(
      "T-BC04-A21 AC-BC04-18 #10 for the current resume R: the source is called once with P and 3 pending suggestions with parsedResumeId P, confidence and needsReview are stored")
  void receivesSuggestions() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r = jsp.givenResume(id, "cv.pdf");
    jsp.parsedResumes.givenFields(P, threeSkillFields());
    jsp.events.clear();

    assertSuccess(jsp.deliverResumeParsed(id, r, P, 3));

    assertThat(jsp.parsedResumes.calls()).containsExactly(P);
    MyProfileDto p = jsp.profile(id);
    assertThat(p.pendingSuggestions())
        .extracting(
            s -> s.fieldId(), s -> s.parsedResumeId(), s -> s.confidence(), s -> s.needsReview())
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(F1, P, 92, false),
            org.assertj.core.groups.Tuple.tuple(F2, P, 55, true),
            org.assertj.core.groups.Tuple.tuple(F3, P, 70, false));
    assertThat(p.pendingSuggestions())
        .filteredOn(s -> s.fieldId().equals(F1))
        .singleElement()
        .satisfies(s -> {
          assertThat(String.valueOf(s.section())).isEqualTo("SKILL");
          assertThat(s.rawValue()).isEqualTo("sql");
          assertThat(s.normalizedValue()).isEqualTo(SQL);
        });
    assertThat(p.skills()).as("nothing confirmed before a decision").isEmpty();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A10 T-SAGA-ResumeIntake-04 current resume R2, #10 for the stale R1: Success, the source is not called, pending suggestions unchanged")
  void staleResume() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r1 = jsp.givenResume(id, "cv-1.pdf");
    ResumeId r2 = jsp.givenResume(id, "cv-2.pdf");
    jsp.parsedResumes.givenFields(P2, threeSkillFields());
    assertSuccess(jsp.deliverResumeParsed(id, r2, P2, 3));
    int callsBefore = jsp.parsedResumes.calls().size();

    assertSuccess(jsp.deliverResumeParsed(id, r1, P, 3));

    assertThat(jsp.parsedResumes.calls()).hasSize(callsBefore);
    assertThat(jsp.profile(id).pendingSuggestions())
        .allSatisfy(s -> assertThat(s.parsedResumeId()).isEqualTo(P2))
        .hasSize(3);
  }

  @Test
  @DisplayName(
      "T-BC04-A22 T-SAGA-ResumeIntake-05 the ParsedResumeSource is unavailable: the handler fails with kind UNAVAILABLE (inbox FAILED, retried), no partial suggestions, seeker unchanged")
  void sourceUnavailable() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r = jsp.givenResume(id, "cv.pdf");
    jsp.parsedResumes.givenFields(P, threeSkillFields());
    jsp.parsedResumes.setUnavailable(true);
    jsp.events.clear();

    Result<Void> result = jsp.deliverResumeParsed(id, r, P, 3);

    assertThat(result.isFailure()).isTrue();
    assertThat(result.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(jsp.profile(id).pendingSuggestions()).isEmpty();
    assertThat(jsp.profile(id).parseFailed()).isFalse();
    assertThat(jsp.events.events()).isEmpty();

    jsp.parsedResumes.setUnavailable(false);
    assertSuccess(jsp.deliverResumeParsed(id, r, P, 3));
    assertThat(jsp.profile(id).pendingSuggestions()).hasSize(3);
  }

  @Test
  @DisplayName(
      "Q-BC04-PL-06 an empty field list for the current resume is stored as zero suggestions (Success)")
  void emptyFieldList() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r = jsp.givenResume(id, "cv.pdf");

    assertSuccess(jsp.deliverResumeParsed(id, r, P2, 0));

    assertThat(jsp.profile(id).pendingSuggestions()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-19 INV-BC04-04 #10 alone never changes confirmed data: an existing confirmed skill stays, the suggestions only fill pendingSuggestions")
  void suggestionsDoNotOverwrite() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(JAVA));
    ResumeId r = jsp.givenResume(id, "cv.pdf");
    jsp.parsedResumes.givenFields(P, threeSkillFields());

    assertSuccess(jsp.deliverResumeParsed(id, r, P, 3));

    assertThat(jsp.profile(id).skills())
        .extracting(s -> s.skillCode(), s -> s.source())
        .containsExactly(org.assertj.core.groups.Tuple.tuple(JAVA, SkillSource.MANUAL));
  }

  @Test
  @DisplayName(
      "AC-BC04-19 AC-BC04-20 AC-BC04-21 accept f1, correct f2 → \"SK-JAVA\", reject f3: f1 and corrected f2 confirmed with source FROM_CV, f3 dropped, nothing pending; #4 and #5(correctedFields=[f2]) published; decisions ACCEPTED / CORRECTED(SK-JAVA) / REJECTED")
  void decide() {
    JobSeekerId id = seekerWithSuggestions();
    ResumeId r = jsp.profile(id).currentResume().resumeId();

    assertSuccess(decide(id, List.of(F1), List.of(new CorrectedField(F2, JAVA)), List.of(F3)));

    MyProfileDto p = jsp.profile(id);
    assertThat(p.skills())
        .extracting(s -> s.skillCode(), s -> s.source())
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(SQL, SkillSource.FROM_CV),
            org.assertj.core.groups.Tuple.tuple(JAVA, SkillSource.FROM_CV));
    assertThat(p.pendingSuggestions()).isEmpty();
    assertThat(jsp.events.eventsOfType(ProfileUpdated.class))
        .singleElement()
        .satisfies(e -> assertThat(e.jobSeekerId()).isEqualTo(id));
    assertThat(jsp.events.eventsOfType(ParsedInformationCorrected.class))
        .containsExactly(new ParsedInformationCorrected(id, r.value(), List.of(F2)));
    assertThat(jsp.profileReader.findParseDecisions(id, r.value()))
        .containsExactlyInAnyOrder(
            new ParseDecisionDto(F1, "ACCEPTED", null),
            new ParseDecisionDto(F2, "CORRECTED", JAVA),
            new ParseDecisionDto(F3, "REJECTED", null));
  }

  @Test
  @DisplayName(
      "AC-BC04-21 accepting only: #4 is published (BC-09 rebuilds the matching profile), #5 is not")
  void acceptOnly() {
    JobSeekerId id = seekerWithSuggestions();

    assertSuccess(decide(id, List.of(F1, F3), List.of(), List.of()));

    assertThat(jsp.events.eventsOfType(ProfileUpdated.class)).hasSize(1);
    assertThat(jsp.events.eventsOfType(ParsedInformationCorrected.class)).isEmpty();
  }

  @Test
  @DisplayName(
      "package §10 ApplyParseSuggestions: an unknown field id → _SUGGESTION_NOT_FOUND (NOT_FOUND); a correction to an unknown skill → _UNKNOWN_SKILL; nothing changes, no event")
  void decisionsRejected() {
    JobSeekerId id = seekerWithSuggestions();
    UUID unknown = UUID.fromString("00000000-0000-4000-a000-0000000000ff");

    assertFailure(
        decide(id, List.of(unknown), List.of(), List.of()),
        Codes.SUGGESTION_NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        decide(id, List.of(), List.of(new CorrectedField(F2, "S9")), List.of()),
        Codes.UNKNOWN_SKILL);

    assertThat(jsp.profile(id).pendingSuggestions()).hasSize(3);
    assertThat(jsp.profile(id).skills()).isEmpty();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "package §8.2 #11 ResumeParsingFailed for the current resume sets parseFailed=true (the UI falls back to the manual form)")
  void parsingFailed() {
    JobSeekerId id = jsp.givenActiveSeeker();
    ResumeId r = jsp.givenResume(id, "cv.pdf");

    assertSuccess(jsp.deliverParsingFailed(id, r));

    assertThat(jsp.profile(id).parseFailed()).isTrue();
  }

  @Test
  @DisplayName(
      "Q-BC04-PL-06 a new #10 for the current resume replaces the pending suggestions instead of adding to them")
  void replacesPending() {
    JobSeekerId id = seekerWithSuggestions();
    ResumeId r = jsp.profile(id).currentResume().resumeId();
    jsp.parsedResumes.givenFields(
        P2, List.of(new ExtractedField(F1, "SKILL", "sql", SQL, 99, false)));

    assertSuccess(jsp.deliverResumeParsed(id, r, P2, 1));

    assertThat(jsp.profile(id).pendingSuggestions())
        .singleElement()
        .satisfies(s -> assertThat(s.parsedResumeId()).isEqualTo(P2));
  }
}
