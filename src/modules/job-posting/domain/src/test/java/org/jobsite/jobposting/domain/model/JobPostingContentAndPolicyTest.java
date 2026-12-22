package org.jobsite.jobposting.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.jobsite.jobposting.domain.policy.ComplianceContext;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.jobposting.domain.service.JobPostingFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** T-BC07-U01, U03, U20 to U22, U24, U25, U29, U32, U33 (package §13.1). */
@Tag("BC-07")
class JobPostingContentAndPolicyTest {

  private static final Instant NOW = Instant.parse("2026-05-01T08:00:00Z");
  private static final LocalDate TODAY = LocalDate.of(2026, 5, 1);
  private static final SchemaOrgCompliance SPEC = new SchemaOrgCompliance();
  private static final PartnerId PARTNER = new PartnerId(UUID.randomUUID());

  private final Set<String> retired = new HashSet<>();

  private final TaxonomyCodeChecker checker =
      new TaxonomyCodeChecker() {
        @Override
        public Set<String> inactiveSkillCodes(Set<SkillCode> codes) {
          Set<String> out = new HashSet<>();
          codes.forEach(c -> {
            if (retired.contains(c.value())) {
              out.add(c.value());
            }
          });
          return out;
        }

        @Override
        public boolean isActiveOccupation(OccupationCode code) {
          return true;
        }

        @Override
        public boolean isValidReferenceCode(ReferenceKind kind, String code) {
          return true;
        }

        @Override
        public Optional<Integer> referenceRank(ReferenceKind kind, String code) {
          return Optional.of(1);
        }

        @Override
        public Optional<String> regionOf(String governorateCode) {
          return Optional.of("WEST_BANK");
        }
      };

  private static JobPostingDetails details(
      WorkArrangement arrangement,
      String governorate,
      GenderRequirementType gender,
      String justification,
      Integer headcount,
      BigDecimal salaryMin,
      BigDecimal salaryMax) {
    return new JobPostingDetails(
        "Accountant",
        Language.EN,
        "Keep the books.",
        Language.EN,
        "OCC-1",
        List.of(new JobPostingDetails.SkillInput("S-1", SkillImportance.REQUIRED)),
        ContractType.FULL_TIME,
        "BACHELOR",
        1,
        4,
        arrangement,
        governorate,
        null,
        gender,
        justification,
        headcount,
        List.of(),
        salaryMin,
        salaryMax,
        salaryMin == null && salaryMax == null ? null : "ILS",
        TODAY.plusDays(30),
        true,
        VisibilityType.PUBLIC,
        null,
        null);
  }

  private Result<JobPostingContent> content(JobPostingDetails d) {
    return JobPostingContent.fromDetails(d, checker);
  }

  private static JobPostingDetails base() {
    return details(
        WorkArrangement.PHYSICAL, "RAMALLAH", GenderRequirementType.ANY, null, 2, null, null);
  }

  private static String code(Result<?> r) {
    assertThat(r.isFailure()).as("expected failure").isTrue();
    return r.error().code();
  }

  private static CanonicalJobPosting job(Function<CanonicalJobPosting, CanonicalJobPosting> f) {
    return f.apply(
        new CanonicalJobPosting(
            "Accountant",
            "Keep the books of a growing company.",
            Language.EN,
            TODAY,
            TODAY.plusDays(30),
            List.of("FULL_TIME"),
            "Partner Co",
            new CanonicalLocation("HEBRON", "DURA"),
            null,
            null,
            List.of(),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            URI.create("https://partner.example/jobs/1"),
            "REF-1"));
  }

  private Result<JobPosting> importJob(CanonicalJobPosting job) {
    return new JobPostingFactory()
        .fromPartnerImport(
            JobPostingId.newId(UUID::randomUUID),
            PARTNER,
            new ExternalJobRef("REF-1"),
            new SourceAttribution("partner.example", URI.create("https://partner.example/jobs/1")),
            job,
            NOW,
            TODAY,
            SPEC,
            checker);
  }

  @Test
  @DisplayName("T-BC07-U01 the transition table holds for every (from, to, actor) triple")
  void transitionTable() {
    int allowed = 0;
    for (JobPostingStatus from : JobPostingStatus.values()) {
      for (JobPostingStatus to : JobPostingStatus.values()) {
        for (StatusActorType actor : StatusActorType.values()) {
          if (JobPostingStatusTransitions.isAllowed(from, to, actor)) {
            allowed++;
            assertThat(from).isNotEqualTo(to).isNotEqualTo(JobPostingStatus.ARCHIVED);
          }
        }
      }
    }
    // per source status, from the §5.2 table: DRAFT 4, ACTIVE 7, PAUSED 5, EXPIRED 4, SUSPENDED 2
    assertThat(allowed).isEqualTo(4 + 7 + 5 + 4 + 2);
  }

  @Test
  @DisplayName("T-BC07-U03 a draft missing a Schema.org required field is not publishable")
  void publishNoncompliant() {
    JobPosting draft =
        new JobPostingFactory()
            .createDraft(
                JobPostingId.newId(UUID::randomUUID),
                new org.jobsite.buildingblocks.sharedkernel.EmployerId(UUID.randomUUID()),
                base(),
                StatusActor.system(),
                NOW,
                checker)
            .value();
    JobPostingContent broken =
        draft.content().withDeadline(new ApplicationDeadline(TODAY.plusDays(5), true));
    JobPosting restored =
        JobPosting.restore(
            JobPostingId.newId(UUID::randomUUID),
            0,
            draft.source(),
            withoutContractType(broken),
            JobPostingStatus.DRAFT,
            null,
            draft.statusHistory(),
            Set.of());
    Result<Void> r = restored.publish(StatusActor.system(), NOW, TODAY, SPEC, checker);
    assertThat(code(r)).isEqualTo(JobPostingErrors.SCHEMA_ORG_NONCOMPLIANT);
    assertThat(r.error().message()).contains("employmentType");
    assertThat(restored.status()).isEqualTo(JobPostingStatus.DRAFT);
    assertThat(restored.pullDomainEvents()).isEmpty();
  }

  private static JobPostingContent withoutContractType(JobPostingContent c) {
    return new JobPostingContent(
        c.title(),
        c.titleLanguage(),
        c.summary(),
        c.summaryLanguage(),
        c.occupation(),
        c.requiredSkills(),
        null,
        c.educationLevel(),
        c.experienceRange(),
        c.workFormat(),
        c.genderRequirement(),
        c.headcount(),
        c.languageRequirements(),
        c.salaryRange(),
        c.deadline(),
        c.visibility(),
        c.externalLink(),
        c.hiringOrganizationName());
  }

  @Test
  @DisplayName(
      "T-BC07-U20 a physical job needs a location, an online job must have none, hybrid may have one")
  void workFormat() {
    assertThat(
            code(
                content(
                    details(
                        WorkArrangement.PHYSICAL,
                        null,
                        GenderRequirementType.ANY,
                        null,
                        1,
                        null,
                        null))))
        .isEqualTo(JobPostingErrors.LOCATION_REQUIRED);
    assertThat(
            code(
                content(
                    details(
                        WorkArrangement.ONLINE,
                        "RAMALLAH",
                        GenderRequirementType.ANY,
                        null,
                        1,
                        null,
                        null))))
        .isEqualTo(JobPostingErrors.VALIDATION_FAILED);
    assertThat(
            content(
                    details(
                        WorkArrangement.HYBRID,
                        "RAMALLAH",
                        GenderRequirementType.ANY,
                        null,
                        1,
                        null,
                        null))
                .isSuccess())
        .isTrue();
  }

  @Test
  @DisplayName("T-BC07-U21 a gender requirement other than ANY needs a justification")
  void gender() {
    assertThat(
            code(
                content(
                    details(
                        WorkArrangement.PHYSICAL,
                        "RAMALLAH",
                        GenderRequirementType.FEMALE,
                        null,
                        1,
                        null,
                        null))))
        .isEqualTo(JobPostingErrors.GENDER_JUSTIFICATION_REQUIRED);
    assertThat(content(base()).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("T-BC07-U22 headcount 0 and a salary range with min above max are invalid")
  void headcountAndSalary() {
    assertThat(
            code(
                content(
                    details(
                        WorkArrangement.PHYSICAL,
                        "RAMALLAH",
                        GenderRequirementType.ANY,
                        null,
                        0,
                        null,
                        null))))
        .isEqualTo(JobPostingErrors.VALIDATION_FAILED);
    Result<JobPostingContent> r =
        content(
            details(
                WorkArrangement.PHYSICAL,
                "RAMALLAH",
                GenderRequirementType.ANY,
                null,
                1,
                new BigDecimal("5000"),
                new BigDecimal("3000")));
    assertThat(code(r)).isEqualTo(JobPostingErrors.VALIDATION_FAILED);
    assertThat(r.error().message()).startsWith("salary");
  }

  @Test
  @DisplayName(
      "T-BC07-U24 a compliant partner job becomes an ACTIVE PARTNER posting with attribution")
  void partnerImport() {
    Result<JobPosting> r = importJob(job(j -> j));
    assertThat(r.isSuccess()).as("import: %s", r).isTrue();
    JobPosting p = r.value();
    assertThat(p.status()).isEqualTo(JobPostingStatus.ACTIVE);
    assertThat(p.source()).isInstanceOf(PartnerSource.class);
    assertThat(((PartnerSource) p.source()).attribution().sourceName())
        .isEqualTo("partner.example");
    assertThat(p.statusHistory()).hasSize(1);
    assertThat(p.statusHistory().get(0).from()).isNull();
    assertThat(p.statusHistory().get(0).actor()).isEqualTo(StatusActorType.PARTNER_IMPORT);
    var event =
        (org.jobsite.jobposting.domain.event.JobPostingEvent.Published) p.pullDomainEvents().get(0);
    assertThat(event.employerId()).isNull();
    assertThat(event.source()).isEqualTo(SourceType.PARTNER);
  }

  @Test
  @DisplayName("T-BC07-U25 an import without backlink or identifier is invalid")
  void partnerImportInvalid() {
    assertThatThrownBy(() -> new SourceAttribution("partner.example", null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new SourceAttribution(" ", URI.create("https://a.example/1")))
        .isInstanceOf(IllegalArgumentException.class);
    Result<JobPosting> noIdentifier =
        importJob(
            job(j ->
                new CanonicalJobPosting(
                    j.title(),
                    j.description(),
                    j.inLanguage(),
                    j.datePosted(),
                    j.validThrough(),
                    j.employmentType(),
                    j.hiringOrganizationName(),
                    j.jobLocation(),
                    j.jobLocationType(),
                    j.occupationalCategory(),
                    j.skills(),
                    j.educationRequirements(),
                    j.experienceMinYears(),
                    j.experienceMaxYears(),
                    j.baseSalaryMin(),
                    j.baseSalaryMax(),
                    j.salaryCurrency(),
                    j.totalJobOpenings(),
                    j.url(),
                    null)));
    assertThat(code(noIdentifier)).isEqualTo(JobPostingErrors.SCHEMA_ORG_NONCOMPLIANT);
  }

  @Test
  @DisplayName(
      "T-BC07-U29 each required field removed in turn gives one violation; employer context exempts three")
  void compliance() {
    CanonicalJobPosting ok = job(j -> j);
    assertThat(SPEC.check(ok, ComplianceContext.PARTNER_SOURCE).compliant()).isTrue();
    List<CanonicalJobPosting> broken = new ArrayList<>();
    broken.add(rebuild(ok, "title", null));
    broken.add(rebuild(ok, "description", null));
    broken.add(rebuild(ok, "validThrough", null));
    broken.add(rebuild(ok, "employmentType", List.of()));
    broken.add(rebuild(ok, "jobLocation", null));
    broken.add(rebuild(ok, "hiringOrganizationName", null));
    broken.add(rebuild(ok, "url", null));
    broken.add(rebuild(ok, "identifier", null));
    List<String> fields =
        List.of(
            "title",
            "description",
            "validThrough",
            "employmentType",
            "jobLocation",
            "hiringOrganizationName",
            "url",
            "identifier");
    for (int i = 0; i < broken.size(); i++) {
      assertThat(SPEC.check(broken.get(i), ComplianceContext.PARTNER_SOURCE).fields())
          .containsExactly(fields.get(i));
    }
    for (String exempt : List.of("hiringOrganizationName", "url", "identifier")) {
      assertThat(
              SPEC.check(rebuild(ok, exempt, null), ComplianceContext.EMPLOYER_SOURCE).compliant())
          .isTrue();
    }
  }

  private static CanonicalJobPosting rebuild(CanonicalJobPosting j, String field, Object value) {
    @SuppressWarnings("unchecked")
    List<String> types = field.equals("employmentType") ? (List<String>) value : j.employmentType();
    return new CanonicalJobPosting(
        field.equals("title") ? (String) value : j.title(),
        field.equals("description") ? (String) value : j.description(),
        j.inLanguage(),
        j.datePosted(),
        field.equals("validThrough") ? (LocalDate) value : j.validThrough(),
        types,
        field.equals("hiringOrganizationName") ? (String) value : j.hiringOrganizationName(),
        field.equals("jobLocation") ? (CanonicalLocation) value : j.jobLocation(),
        j.jobLocationType(),
        j.occupationalCategory(),
        j.skills(),
        j.educationRequirements(),
        j.experienceMinYears(),
        j.experienceMaxYears(),
        j.baseSalaryMin(),
        j.baseSalaryMax(),
        j.salaryCurrency(),
        j.totalJobOpenings(),
        field.equals("url") ? (URI) value : j.url(),
        field.equals("identifier") ? (String) value : j.identifier());
  }

  @Test
  @DisplayName("T-BC07-U32 optional structured fields may be empty; an inactive skill is refused")
  void partnerOptionalAndInactive() {
    Result<JobPosting> bare = importJob(job(j -> j));
    assertThat(bare.isSuccess()).isTrue();
    assertThat(bare.value().requiredSkills()).isEmpty();
    assertThat(bare.value().occupation()).isNull();
    assertThat(bare.value().educationLevel()).isNull();

    retired.add("S-OLD");
    Result<JobPosting> inactive =
        importJob(
            job(j ->
                new CanonicalJobPosting(
                    j.title(),
                    j.description(),
                    j.inLanguage(),
                    j.datePosted(),
                    j.validThrough(),
                    j.employmentType(),
                    j.hiringOrganizationName(),
                    j.jobLocation(),
                    j.jobLocationType(),
                    j.occupationalCategory(),
                    List.of("S-OLD"),
                    j.educationRequirements(),
                    j.experienceMinYears(),
                    j.experienceMaxYears(),
                    j.baseSalaryMin(),
                    j.baseSalaryMax(),
                    j.salaryCurrency(),
                    j.totalJobOpenings(),
                    j.url(),
                    j.identifier())));
    assertThat(code(inactive)).isEqualTo(JobPostingErrors.INACTIVE_TAXONOMY_CODE);
  }

  @Test
  @DisplayName("T-BC07-U33 the reimport decision for every status and validThrough side")
  void reimport() {
    for (JobPostingStatus s : JobPostingStatus.values()) {
      for (LocalDate through : List.of(TODAY.plusDays(1), TODAY.minusDays(1))) {
        ReimportDecision expected =
            switch (s) {
              case ACTIVE -> ReimportDecision.UPDATE_WITH_EVENT;
              case EXPIRED ->
                  through.isAfter(TODAY) ? ReimportDecision.RENEW : ReimportDecision.UPDATE_SILENT;
              case ARCHIVED -> ReimportDecision.REJECT;
              default -> ReimportDecision.UPDATE_SILENT;
            };
        assertThat(PartnerReimportPolicy.decide(s, through, TODAY)).isEqualTo(expected);
      }
    }
  }
}
