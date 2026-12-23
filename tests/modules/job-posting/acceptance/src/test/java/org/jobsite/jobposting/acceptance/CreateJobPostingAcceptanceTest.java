package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.Details;
import org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.query.JobPostingDetailsView;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.jobsite.jobposting.domain.model.GenderRequirementType;
import org.jobsite.jobposting.domain.model.JobPostingDetails.LanguageInput;
import org.jobsite.jobposting.domain.model.JobPostingDetails.SkillInput;
import org.jobsite.jobposting.domain.model.SkillImportance;
import org.jobsite.jobposting.domain.model.VisibilityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S1 — create a posting with the structured form; read it back (US-36 AC1–2). */
@Tag("BC-07")
class CreateJobPostingAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  @Test
  @DisplayName(
      "T-BC07-A01 AC-BC07-02 CreateJobPosting by a member of E: saved in DRAFT with EmployerSource(E); history null->DRAFT (EMPLOYER, user); no outbox event")
  void createsDraft() {
    Emp e = h.givenEmployer();

    JobPostingId id = assertSuccess(h.create(e.actor(), h.details()));

    JobPostingView v = h.view(id);
    assertThat(v.jobPostingId()).isEqualTo(id);
    assertThat(v.status()).isEqualTo("DRAFT");
    assertThat(v.sourceType()).isEqualTo("EMPLOYER");
    assertThat(v.employerId()).isEqualTo(e.employerId());
    assertThat(v.partnerId()).isNull();
    assertThat(v.publishedAt()).isNull();
    assertThat(v.searchable()).isFalse();
    List<JobPostingStatusChangeView> history = h.history(id);
    assertThat(history).hasSize(1);
    assertThat(history.get(0).fromStatus()).isNull();
    assertThat(history.get(0).toStatus()).isEqualTo("DRAFT");
    assertThat(history.get(0).actorType()).isEqualTo("EMPLOYER");
    assertThat(history.get(0).actorId()).isEqualTo(e.owner().value());
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A02 CreateJobPosting by a user without employer membership -> JOB_POSTING_NOT_EMPLOYER_MEMBER (FORBIDDEN); nothing saved, no event")
  void notAMember() {
    Actor stranger = TestActors.employerOwner(h.newUser());

    assertFailure(h.create(stranger, h.details()), Codes.NOT_EMPLOYER_MEMBER, ErrorKind.FORBIDDEN);

    assertThat(h.postings.count()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A26 G-XQ-34 a kernel Actor with role EMPLOYER_RECRUITER: membership looked up by actor.userAccountId(); posting created for the recruiter's employer")
  void recruiterCreates() {
    Emp e = h.givenEmployer();
    Actor recruiter = h.givenRecruiter(e);

    JobPostingId id = assertSuccess(h.create(recruiter, h.details()));

    assertThat(h.memberships.lookups()).contains(recruiter.userAccountId());
    assertThat(h.view(id).employerId()).isEqualTo(e.employerId());
    assertThat(h.history(id).get(0).actorId()).isEqualTo(recruiter.userAccountId().value());
  }

  @Test
  @DisplayName(
      "AC-BC07-01 every structured-form field (title, summary, skills, contract type, education, deadline + autoClose, work format + location, gender, headcount, languages with level, salary, visibility, external link) is stored and returned")
  void everyFieldRoundTrip() {
    Emp e = h.givenEmployer();
    Details d =
        h.details()
            .title("Welder")
            .summary("Weld steel frames.")
            .occupation(FakeTaxonomyCodeChecker.WELDER)
            .contractType(ContractType.PROJECT_BASED)
            .education(FakeTaxonomyCodeChecker.DIPLOMA)
            .experience(1, 3)
            .work(
                WorkArrangement.HYBRID,
                FakeTaxonomyCodeChecker.HEBRON,
                FakeTaxonomyCodeChecker.DURA)
            .gender(GenderRequirementType.MALE, "Heavy lifting under labour law art. 101")
            .headcount(3)
            .languages(new LanguageInput(Language.AR, "FLUENT"))
            .salary("3500.00", "4500.00")
            .deadline(h.today().plusDays(20), false)
            .visibility(VisibilityType.TARGETED, "vocational graduates");
    d.requiredSkills =
        new ArrayList<>(
            List.of(
                new SkillInput(FakeTaxonomyCodeChecker.WELDING, SkillImportance.REQUIRED),
                new SkillInput(FakeTaxonomyCodeChecker.EXCEL, SkillImportance.PREFERRED)));
    d.titleLanguage = Language.AR;
    d.summaryLanguage = Language.AR;
    d.externalLink = URI.create("https://careers.acme.test/jobs/welder");

    JobPostingId id = assertSuccess(h.create(e.actor(), d));

    JobPostingView v = h.view(id);
    assertThat(v.title()).isEqualTo("Welder");
    assertThat(v.titleLanguage()).isEqualToIgnoringCase("AR");
    assertThat(v.summary()).isEqualTo("Weld steel frames.");
    assertThat(v.summaryLanguage()).isEqualToIgnoringCase("AR");
    assertThat(v.occupationCode()).isEqualTo(FakeTaxonomyCodeChecker.WELDER);
    assertThat(v.requiredSkills())
        .containsExactlyInAnyOrder(
            new RequiredSkillView(FakeTaxonomyCodeChecker.WELDING, "REQUIRED"),
            new RequiredSkillView(FakeTaxonomyCodeChecker.EXCEL, "PREFERRED"));
    assertThat(v.contractType()).isEqualTo("PROJECT_BASED");
    assertThat(v.educationLevel()).isEqualTo(FakeTaxonomyCodeChecker.DIPLOMA);
    assertThat(v.experienceMin()).isEqualTo(1);
    assertThat(v.experienceMax()).isEqualTo(3);
    assertThat(v.workArrangement()).isEqualTo("HYBRID");
    assertThat(v.governorate()).isEqualTo(FakeTaxonomyCodeChecker.HEBRON);
    assertThat(v.locality()).isEqualTo(FakeTaxonomyCodeChecker.DURA);
    assertThat(v.genderRequirement()).isEqualTo("MALE");
    assertThat(v.headcount()).isEqualTo(3);
    assertThat(v.languageRequirements())
        .extracting(
            l -> l.language().toUpperCase(java.util.Locale.ROOT),
            LanguageRequirementView::levelCode)
        .containsExactly(org.assertj.core.groups.Tuple.tuple("AR", "FLUENT"));
    assertThat(v.salaryMin()).isEqualByComparingTo(new BigDecimal("3500"));
    assertThat(v.salaryMax()).isEqualByComparingTo(new BigDecimal("4500"));
    assertThat(v.salaryCurrency()).isEqualTo("ILS");
    assertThat(v.deadline()).isEqualTo(h.today().plusDays(20));
    assertThat(v.autoClose()).isFalse();
    assertThat(v.visibility()).isEqualTo("TARGETED");
    assertThat(v.visibilityAudience()).isEqualTo("vocational graduates");
    assertThat(v.externalLink()).isEqualTo(URI.create("https://careers.acme.test/jobs/welder"));
  }

  @Test
  @DisplayName(
      "T-BC07-A29 AC-BC07-36 CX-04 languageRequirements [{AR, NATIVE}, {EN, FLUENT}] against the BC-02 LANGUAGE_LEVEL seed -> created; [{EN, C1}] -> JOB_POSTING_INVALID_REFERENCE_CODE naming languageRequirements[0].levelCode")
  void languageLevels() {
    Emp e = h.givenEmployer();

    JobPostingId ok =
        assertSuccess(
            h.create(
                e.actor(),
                h.details()
                    .languages(
                        new LanguageInput(Language.AR, "NATIVE"),
                        new LanguageInput(Language.EN, "FLUENT"))));
    assertThat(h.view(ok).languageRequirements())
        .extracting(LanguageRequirementView::levelCode)
        .containsExactlyInAnyOrder("NATIVE", "FLUENT");

    Result<JobPostingId> bad =
        h.create(e.actor(), h.details().languages(new LanguageInput(Language.EN, "C1")));
    assertFailure(bad, Codes.INVALID_REFERENCE_CODE, ErrorKind.VALIDATION);
    assertThat(bad.error().message()).contains("languageRequirements[0].levelCode");
    assertThat(h.postings.count()).isOne();
  }

  private record Case(String name, Consumer<Details> change, String code) {}

  @Test
  @DisplayName(
      "AC-BC07-02 INV-BC07-11/12/13 missing or invalid required fields are rejected also for a Draft: VALIDATION_FAILED naming the field, LOCATION_REQUIRED, GENDER_JUSTIFICATION_REQUIRED, INVALID_REFERENCE_CODE (all VALIDATION); nothing saved, no event")
  void requiredFieldsValidated() {
    Emp e = h.givenEmployer();
    List<Case> cases =
        List.of(
            new Case("title", d -> d.title(null), Codes.VALIDATION_FAILED),
            new Case("title", d -> d.title("x".repeat(201)), Codes.VALIDATION_FAILED),
            new Case("summary", d -> d.summary(" "), Codes.VALIDATION_FAILED),
            new Case("contractType", d -> d.contractType(null), Codes.VALIDATION_FAILED),
            new Case("educationLevel", d -> d.education(null), Codes.VALIDATION_FAILED),
            new Case("occupationCode", d -> d.occupation(null), Codes.VALIDATION_FAILED),
            new Case("requiredSkills", d -> d.skills(), Codes.VALIDATION_FAILED),
            new Case(
                "requiredSkills",
                d -> d.skills(FakeTaxonomyCodeChecker.JAVA, FakeTaxonomyCodeChecker.JAVA),
                Codes.VALIDATION_FAILED),
            new Case("headcount", d -> d.headcount(0), Codes.VALIDATION_FAILED),
            new Case("headcount", d -> d.headcount(null), Codes.VALIDATION_FAILED),
            new Case("salary", d -> d.salary("5000", "3000"), Codes.VALIDATION_FAILED),
            new Case("salary", d -> d.salary("-1", "3000"), Codes.VALIDATION_FAILED),
            new Case("experience", d -> d.experience(5, 2), Codes.VALIDATION_FAILED),
            new Case("deadline", d -> d.deadline(null, true), Codes.VALIDATION_FAILED),
            new Case("visibility", d -> d.visibility(null, null), Codes.VALIDATION_FAILED),
            new Case(
                "visibilityAudience",
                d -> d.visibility(VisibilityType.TARGETED, " "),
                Codes.VALIDATION_FAILED),
            new Case(
                "languageRequirements",
                d ->
                    d.languages(
                        new LanguageInput(Language.EN, "BASIC"),
                        new LanguageInput(Language.EN, "FLUENT")),
                Codes.VALIDATION_FAILED),
            new Case(
                "governorate",
                d -> d.work(WorkArrangement.ONLINE, FakeTaxonomyCodeChecker.RAMALLAH, null),
                Codes.VALIDATION_FAILED),
            new Case(
                "location",
                d -> d.work(WorkArrangement.PHYSICAL, null, null),
                Codes.LOCATION_REQUIRED),
            new Case(
                "location",
                d -> d.work(WorkArrangement.HYBRID, null, null),
                Codes.LOCATION_REQUIRED),
            new Case(
                "genderJustification",
                d -> d.gender(GenderRequirementType.FEMALE, null),
                Codes.GENDER_JUSTIFICATION_REQUIRED),
            new Case(
                "genderJustification",
                d -> d.gender(GenderRequirementType.MALE, "  "),
                Codes.GENDER_JUSTIFICATION_REQUIRED),
            new Case("educationLevel", d -> d.education("PHD-X"), Codes.INVALID_REFERENCE_CODE),
            new Case(
                "governorate",
                d -> d.work(WorkArrangement.PHYSICAL, "ATLANTIS", null),
                Codes.INVALID_REFERENCE_CODE),
            new Case(
                "locality",
                d -> d.work(WorkArrangement.PHYSICAL, FakeTaxonomyCodeChecker.RAMALLAH, "NOWHERE"),
                Codes.INVALID_REFERENCE_CODE));

    for (Case c : cases) {
      Details d = h.details();
      c.change().accept(d);
      Result<JobPostingId> r = h.create(e.actor(), d);
      assertThat(r.isFailure()).as("%s -> expected %s", c.name(), c.code()).isTrue();
      assertThat(r.error().code()).as(c.name()).isEqualTo(c.code());
      assertThat(r.error().kind()).as(c.name()).isEqualTo(ErrorKind.VALIDATION);
      if (Set.of(
              "title",
              "summary",
              "contractType",
              "educationLevel",
              "requiredSkills",
              "headcount",
              "deadline")
          .contains(c.name())) {
        assertThat(r.error().message()).as(c.name() + " names the field").contains(c.name());
      }
    }
    assertThat(h.postings.count()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-02 U23 at level A: a missing contractType names the field in the error; valid variants (ONLINE without location, FEMALE with justification, no salary) are saved as DRAFT")
  void namingAndValidVariants() {
    Emp e = h.givenEmployer();

    Result<JobPostingId> missing = h.create(e.actor(), h.details().contractType(null));
    assertFailure(missing, Codes.VALIDATION_FAILED);
    assertThat(missing.error().message()).contains("contractType");

    JobPostingId online =
        assertSuccess(h.create(e.actor(), h.details().work(WorkArrangement.ONLINE, null, null)));
    assertThat(h.view(online).workArrangement()).isEqualTo("ONLINE");
    assertThat(h.view(online).governorate()).isNull();
    JobPostingId female =
        assertSuccess(
            h.create(
                e.actor(),
                h.details()
                    .gender(GenderRequirementType.FEMALE, "Women's shelter staff (NFR-158)")));
    assertThat(h.view(female).genderRequirement()).isEqualTo("FEMALE");
    JobPostingId noSalary = assertSuccess(h.create(e.actor(), h.details().salary(null, null)));
    assertThat(h.view(noSalary).salaryMin()).isNull();
    assertThat(h.view(noSalary).status()).isEqualTo("DRAFT");
  }

  @Test
  @DisplayName(
      "GetJobPosting (package §10): the owner and an ADMIN read it; another employer's member -> JOB_POSTING_NOT_OWNER (FORBIDDEN, Q-BC07-P17); unknown id -> JOB_POSTING_NOT_FOUND")
  void getAuthorization() {
    Emp a = h.givenEmployer();
    Emp b = h.givenEmployer();
    JobPostingId id = h.givenDraft(a);

    JobPostingDetailsView own = assertSuccess(h.getAs(a.actor(), id));
    assertThat(own.jobPostingId()).isEqualTo(id);
    assertThat(own.status()).isEqualTo("DRAFT");
    assertThat(assertSuccess(h.getAs(JobPostingHarness.admin(), id)).status()).isEqualTo("DRAFT");
    assertFailure(h.getAs(b.actor(), id), Codes.NOT_OWNER, ErrorKind.FORBIDDEN);
    assertFailure(
        h.getAs(a.actor(), new JobPostingId(UUID.randomUUID())),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }
}
