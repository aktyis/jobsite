package org.jobsite.jobposting.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.Currency;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.jobsite.jobposting.domain.model.JobPostingDetails.LanguageInput;
import org.jobsite.jobposting.domain.model.JobPostingDetails.SkillInput;
import org.jobsite.jobposting.domain.policy.EmploymentTypeMapping;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;

/**
 * Everything the structured form carries (package §5.1), as one immutable value. Validation lives
 * in {@link #fromDetails} (INV-BC07-11/12/13), never in the constructor: a persisted row is not
 * re-validated on load (P3-BC07-S1).
 */
public record JobPostingContent(
    String title,
    Language titleLanguage,
    String summary,
    Language summaryLanguage,
    OccupationCode occupation,
    Set<RequiredSkill> requiredSkills,
    ContractType contractType,
    EducationLevel educationLevel,
    ExperienceRange experienceRange,
    WorkFormat workFormat,
    GenderRequirement genderRequirement,
    int headcount,
    Set<LanguageProficiency> languageRequirements,
    SalaryRange salaryRange,
    ApplicationDeadline deadline,
    PostingVisibility visibility,
    URI externalLink,
    String hiringOrganizationName) {

  static final int MAX_TITLE = 200;
  static final int MAX_SUMMARY = 10_000;

  public JobPostingContent {
    Objects.requireNonNull(workFormat, "workFormat");
    Objects.requireNonNull(genderRequirement, "genderRequirement");
    Objects.requireNonNull(deadline, "deadline");
    Objects.requireNonNull(visibility, "visibility");
    requiredSkills = requiredSkills == null ? Set.of() : Set.copyOf(requiredSkills);
    languageRequirements =
        languageRequirements == null ? Set.of() : Set.copyOf(languageRequirements);
  }

  // ------------------------------------------------------------------ employer form

  /** Validates the employer form and checks its reference codes (create and edit). */
  public static Result<JobPostingContent> fromDetails(
      JobPostingDetails d, TaxonomyCodeChecker checker) {
    if (blank(d.title()) || d.title().length() > MAX_TITLE) {
      return fail("title", "is required, at most 200 characters");
    }
    if (d.titleLanguage() == null) {
      return fail("titleLanguage", "is required");
    }
    if (blank(d.summary()) || d.summary().length() > MAX_SUMMARY) {
      return fail("summary", "is required, at most 10000 characters");
    }
    if (d.summaryLanguage() == null) {
      return fail("summaryLanguage", "is required");
    }
    if (blank(d.occupationCode())) {
      return fail("occupationCode", "is required");
    }
    Result<OccupationCode> occupation = OccupationCode.of(d.occupationCode());
    if (occupation.isFailure()) {
      return fail("occupationCode", "is not a valid code");
    }
    Result<Set<RequiredSkill>> skills = skills(d.requiredSkills());
    if (skills.isFailure()) {
      return Result.failure(skills.error());
    }
    if (d.contractType() == null) {
      return fail("contractType", "is required");
    }
    if (blank(d.educationLevel())) {
      return fail("educationLevel", "is required");
    }
    Result<ExperienceRange> experience = experience(d.experienceMin(), d.experienceMax());
    if (experience.isFailure()) {
      return Result.failure(experience.error());
    }
    Result<WorkFormat> work = workFormat(d.workArrangement(), d.governorate(), d.locality());
    if (work.isFailure()) {
      return Result.failure(work.error());
    }
    Result<GenderRequirement> gender = gender(d.genderRequirement(), d.genderJustification());
    if (gender.isFailure()) {
      return Result.failure(gender.error());
    }
    if (d.headcount() == null || d.headcount() < 1) {
      return fail("headcount", "must be at least 1");
    }
    Result<Set<LanguageProficiency>> languages = languages(d.languageRequirements());
    if (languages.isFailure()) {
      return Result.failure(languages.error());
    }
    Result<SalaryRange> salary = salary(d.salaryMin(), d.salaryMax(), d.salaryCurrency());
    if (salary.isFailure()) {
      return Result.failure(salary.error());
    }
    if (d.deadline() == null) {
      return fail("deadline", "is required");
    }
    Result<PostingVisibility> visibility = visibility(d.visibility(), d.visibilityAudience());
    if (visibility.isFailure()) {
      return Result.failure(visibility.error());
    }
    if (d.externalLink() != null && !absoluteHttp(d.externalLink())) {
      return fail("externalLink", "must be an absolute http(s) URL");
    }
    Result<EducationLevel> education = education(d.educationLevel(), checker);
    if (education.isFailure()) {
      return Result.failure(education.error());
    }
    Result<Void> codes = checkLocationCodes(work.value().location(), checker);
    if (codes.isFailure()) {
      return Result.failure(codes.error());
    }
    Result<Void> levels = checkLanguageLevels(languages.value(), checker);
    if (levels.isFailure()) {
      return Result.failure(levels.error());
    }
    return Result.success(
        new JobPostingContent(
            d.title().trim(),
            d.titleLanguage(),
            d.summary().trim(),
            d.summaryLanguage(),
            occupation.value(),
            skills.value(),
            d.contractType(),
            education.value(),
            experience.value(),
            work.value(),
            gender.value(),
            d.headcount(),
            languages.value(),
            salary.value(),
            new ApplicationDeadline(d.deadline(), d.autoClose()),
            visibility.value(),
            d.externalLink(),
            null));
  }

  /** Visibility rules (INV-BC07-12): TARGETED needs an audience, the others must have none. */
  public static Result<PostingVisibility> visibility(VisibilityType type, String audience) {
    if (type == null) {
      return fail("visibility", "is required");
    }
    boolean targeted = type == VisibilityType.TARGETED;
    if (targeted && blank(audience)) {
      return fail("visibilityAudience", "is required for a targeted posting");
    }
    if (!targeted && !blank(audience)) {
      return fail("visibilityAudience", "must be empty unless the posting is targeted");
    }
    return Result.success(new PostingVisibility(type, targeted ? audience.trim() : null));
  }

  private static Result<Set<RequiredSkill>> skills(List<SkillInput> inputs) {
    if (inputs == null || inputs.isEmpty()) {
      return fail("requiredSkills", "needs at least one skill");
    }
    Set<RequiredSkill> out = new LinkedHashSet<>();
    Set<String> seen = new LinkedHashSet<>();
    for (SkillInput in : inputs) {
      if (in == null || in.importance() == null) {
        return fail("requiredSkills", "every skill needs a code and an importance");
      }
      Result<SkillCode> code = SkillCode.of(in.skillCode());
      if (code.isFailure()) {
        return fail("requiredSkills", "contains an invalid skill code");
      }
      if (!seen.add(code.value().value())) {
        return fail("requiredSkills", "contains a duplicate skill");
      }
      out.add(new RequiredSkill(code.value(), in.importance()));
    }
    return Result.success(out);
  }

  private static Result<ExperienceRange> experience(Integer min, Integer max) {
    if (min == null && max == null) {
      return Result.success(null);
    }
    Result<ExperienceRange> r = ExperienceRange.of(min, max);
    return r.isFailure() ? fail("experience", "is not a valid range") : r;
  }

  private static Result<WorkFormat> workFormat(
      WorkArrangement arrangement, String governorate, String locality) {
    if (arrangement == null) {
      return fail("workArrangement", "is required");
    }
    if (arrangement == WorkArrangement.ONLINE) {
      if (!blank(governorate) || !blank(locality)) {
        return fail("governorate", "must be empty for an online job");
      }
      return Result.success(new WorkFormat(arrangement, null));
    }
    if (blank(governorate)) {
      return Result.failure(JobPostingErrors.locationRequired());
    }
    return Result.success(
        new WorkFormat(arrangement, new Location(governorate, blank(locality) ? null : locality)));
  }

  private static Result<GenderRequirement> gender(
      GenderRequirementType type, String justification) {
    GenderRequirementType t = type == null ? GenderRequirementType.ANY : type;
    if (t == GenderRequirementType.ANY) {
      return Result.success(new GenderRequirement(t, null));
    }
    if (blank(justification)) {
      return Result.failure(JobPostingErrors.genderJustificationRequired());
    }
    return Result.success(new GenderRequirement(t, justification.trim()));
  }

  private static Result<Set<LanguageProficiency>> languages(List<LanguageInput> inputs) {
    Set<LanguageProficiency> out = new LinkedHashSet<>();
    Set<Language> seen = new LinkedHashSet<>();
    for (LanguageInput in : inputs == null ? List.<LanguageInput>of() : inputs) {
      if (in == null || in.language() == null || blank(in.levelCode())) {
        return fail("languageRequirements", "every entry needs a language and a level");
      }
      if (!seen.add(in.language())) {
        return fail("languageRequirements", "has more than one entry for a language");
      }
      out.add(new LanguageProficiency(in.language(), in.levelCode()));
    }
    return Result.success(out);
  }

  private static Result<SalaryRange> salary(BigDecimal min, BigDecimal max, String currency) {
    if (min == null && max == null) {
      return Result.success(null);
    }
    Currency c;
    try {
      c = blank(currency) ? null : Currency.getInstance(currency.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return fail("salary", "has an unknown currency");
    }
    Result<SalaryRange> r = SalaryRange.of(scale(min), scale(max), c);
    return r.isFailure() ? fail("salary", "is not a valid range") : r;
  }

  private static BigDecimal scale(BigDecimal v) {
    return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
  }

  private static Result<EducationLevel> education(String code, TaxonomyCodeChecker checker) {
    return checker
        .referenceRank(ReferenceKind.EDUCATION_LEVEL, code)
        .<Result<EducationLevel>>map(rank -> Result.success(new EducationLevel(code, rank)))
        .orElseGet(() -> Result.failure(JobPostingErrors.invalidReferenceCode("educationLevel")));
  }

  private static Result<Void> checkLocationCodes(Location location, TaxonomyCodeChecker checker) {
    if (location == null) {
      return Result.success();
    }
    if (!checker.isValidReferenceCode(ReferenceKind.GOVERNORATE, location.governorateCode())) {
      return Result.failure(JobPostingErrors.invalidReferenceCode("governorate"));
    }
    if (location.localityCode() != null
        && !checker.isValidReferenceCode(ReferenceKind.LOCALITY, location.localityCode())) {
      return Result.failure(JobPostingErrors.invalidReferenceCode("locality"));
    }
    return Result.success();
  }

  /** Language levels must be active LANGUAGE_LEVEL items (CX-04); also re-checked at publish. */
  public static Result<Void> checkLanguageLevels(
      Set<LanguageProficiency> languages, TaxonomyCodeChecker checker) {
    int i = 0;
    for (LanguageProficiency l : languages) {
      if (!checker.isValidReferenceCode(ReferenceKind.LANGUAGE_LEVEL, l.levelCode())) {
        return Result.failure(
            JobPostingErrors.invalidReferenceCode("languageRequirements[" + i + "].levelCode"));
      }
      i++;
    }
    return Result.success();
  }

  // ------------------------------------------------------------------ partner canonical job

  /** Maps a partner's canonical job; structured fields only when present (G-XQ-39). */
  public static Result<JobPostingContent> fromCanonical(
      CanonicalJobPosting job, TaxonomyCodeChecker checker) {
    OccupationCode occupation = null;
    if (!blank(job.occupationalCategory())) {
      Result<OccupationCode> o = OccupationCode.of(job.occupationalCategory());
      if (o.isFailure()) {
        return fail("occupationalCategory", "is not a valid code");
      }
      occupation = o.value();
      if (!checker.isActiveOccupation(occupation)) {
        return Result.failure(JobPostingErrors.inactiveTaxonomyCode());
      }
    }
    Set<RequiredSkill> skills = new LinkedHashSet<>();
    Set<SkillCode> codes = new LinkedHashSet<>();
    for (String s : job.skills()) {
      Result<SkillCode> code = SkillCode.of(s);
      if (code.isFailure()) {
        return fail("skills", "contains an invalid skill code");
      }
      codes.add(code.value());
      skills.add(new RequiredSkill(code.value(), SkillImportance.REQUIRED));
    }
    if (!codes.isEmpty() && !checker.inactiveSkillCodes(codes).isEmpty()) {
      return Result.failure(JobPostingErrors.inactiveTaxonomyCode());
    }
    EducationLevel education = null;
    if (!blank(job.educationRequirements())) {
      Result<EducationLevel> e = education(job.educationRequirements(), checker);
      if (e.isFailure()) {
        return fail("educationRequirements", "is not an active reference code");
      }
      education = e.value();
    }
    Result<ExperienceRange> experience =
        experience(job.experienceMinYears(), job.experienceMaxYears());
    if (experience.isFailure()) {
      return Result.failure(experience.error());
    }
    Result<SalaryRange> salary =
        salary(job.baseSalaryMin(), job.baseSalaryMax(), job.salaryCurrency());
    if (salary.isFailure()) {
      return Result.failure(salary.error());
    }
    WorkFormat work;
    CanonicalLocation l = job.jobLocation();
    if (l != null && !blank(l.governorate())) {
      Location location = new Location(l.governorate(), blank(l.locality()) ? null : l.locality());
      Result<Void> valid = checkLocationCodes(location, checker);
      if (valid.isFailure()) {
        return Result.failure(valid.error());
      }
      work = new WorkFormat(WorkArrangement.PHYSICAL, location);
    } else {
      work = new WorkFormat(WorkArrangement.ONLINE, null);
    }
    ContractType contract =
        job.employmentType().stream()
            .map(EmploymentTypeMapping::fromSchemaOrg)
            .flatMap(java.util.Optional::stream)
            .findFirst()
            .orElse(null);
    int headcount =
        job.totalJobOpenings() != null && job.totalJobOpenings() >= 1 ? job.totalJobOpenings() : 1;
    return Result.success(
        new JobPostingContent(
            job.title().trim(),
            job.inLanguage(),
            job.description().trim(),
            job.inLanguage(),
            occupation,
            skills,
            contract,
            education,
            experience.value(),
            work,
            new GenderRequirement(GenderRequirementType.ANY, null),
            headcount,
            Set.of(),
            salary.value(),
            new ApplicationDeadline(job.validThrough(), true),
            new PostingVisibility(VisibilityType.PUBLIC, null),
            null,
            job.hiringOrganizationName()));
  }

  // ------------------------------------------------------------------ derived

  public JobPostingContent withDeadline(ApplicationDeadline next) {
    return new JobPostingContent(
        title,
        titleLanguage,
        summary,
        summaryLanguage,
        occupation,
        requiredSkills,
        contractType,
        educationLevel,
        experienceRange,
        workFormat,
        genderRequirement,
        headcount,
        languageRequirements,
        salaryRange,
        next,
        visibility,
        externalLink,
        hiringOrganizationName);
  }

  public JobPostingContent withVisibility(PostingVisibility next) {
    return new JobPostingContent(
        title,
        titleLanguage,
        summary,
        summaryLanguage,
        occupation,
        requiredSkills,
        contractType,
        educationLevel,
        experienceRange,
        workFormat,
        genderRequirement,
        headcount,
        languageRequirements,
        salaryRange,
        deadline,
        next,
        externalLink,
        hiringOrganizationName);
  }

  /** The §8.1 {@code changedFields} vocabulary: form fields that differ from {@code next}. */
  public List<String> changedFields(JobPostingContent next) {
    List<String> out = new ArrayList<>();
    if (!Objects.equals(title, next.title) || !Objects.equals(titleLanguage, next.titleLanguage)) {
      out.add("title");
    }
    if (!Objects.equals(summary, next.summary)
        || !Objects.equals(summaryLanguage, next.summaryLanguage)) {
      out.add("summary");
    }
    if (!Objects.equals(occupation, next.occupation)) {
      out.add("occupation");
    }
    if (!requiredSkills.equals(next.requiredSkills)) {
      out.add("requiredSkills");
    }
    if (contractType != next.contractType) {
      out.add("contractType");
    }
    if (!sameCode(educationLevel, next.educationLevel)) {
      out.add("educationLevel");
    }
    if (!Objects.equals(experienceRange, next.experienceRange)) {
      out.add("experienceRange");
    }
    if (workFormat.arrangement() != next.workFormat.arrangement()) {
      out.add("workFormat");
    }
    if (!Objects.equals(workFormat.location(), next.workFormat.location())) {
      out.add("location");
    }
    if (!genderRequirement.equals(next.genderRequirement)) {
      out.add("genderRequirement");
    }
    if (headcount != next.headcount) {
      out.add("headcount");
    }
    if (!languageRequirements.equals(next.languageRequirements)) {
      out.add("languageRequirements");
    }
    if (!sameSalary(salaryRange, next.salaryRange)) {
      out.add("salaryRange");
    }
    if (!deadline.equals(next.deadline)) {
      out.add("deadline");
    }
    if (!visibility.equals(next.visibility)) {
      out.add("visibility");
    }
    if (!Objects.equals(externalLink, next.externalLink)) {
      out.add("externalLink");
    }
    return out;
  }

  /** True when every field, including the partner's organisation name, is the same. */
  public boolean sameAs(JobPostingContent other) {
    return changedFields(other).isEmpty()
        && Objects.equals(hiringOrganizationName, other.hiringOrganizationName);
  }

  /** The Published Language view of this content (package §7 mapper), for one source. */
  public CanonicalJobPosting toCanonical(PostingSource source, java.time.LocalDate datePosted) {
    List<String> employment =
        contractType == null ? List.of() : List.of(EmploymentTypeMapping.toSchemaOrg(contractType));
    Location l = workFormat.location();
    boolean online = workFormat.arrangement() == WorkArrangement.ONLINE;
    URI url = null;
    String identifier = null;
    if (source instanceof PartnerSource p) {
      url = p.attribution().backlinkUrl();
      identifier = p.externalJobRef().value();
    }
    return new CanonicalJobPosting(
        title,
        summary,
        titleLanguage,
        datePosted,
        deadline.date(),
        employment,
        hiringOrganizationName,
        l == null ? null : new CanonicalLocation(l.governorateCode(), l.localityCode()),
        online ? SchemaOrgCompliance.TELECOMMUTE : null,
        occupation == null ? null : occupation.value(),
        requiredSkills.stream().map(s -> s.code().value()).sorted().toList(),
        educationLevel == null ? null : educationLevel.code(),
        experienceRange == null ? null : experienceRange.minYears(),
        experienceRange == null ? null : experienceRange.maxYears(),
        salaryRange == null ? null : salaryRange.min(),
        salaryRange == null ? null : salaryRange.max(),
        salaryRange == null ? null : salaryRange.currency().getCurrencyCode(),
        headcount,
        url,
        identifier);
  }

  private static boolean sameCode(EducationLevel a, EducationLevel b) {
    return a == null ? b == null : b != null && a.code().equals(b.code());
  }

  private static boolean sameSalary(SalaryRange a, SalaryRange b) {
    if (a == null || b == null) {
      return a == null && b == null;
    }
    return cmp(a.min(), b.min()) && cmp(a.max(), b.max()) && a.currency().equals(b.currency());
  }

  private static boolean cmp(BigDecimal a, BigDecimal b) {
    return a == null ? b == null : b != null && a.compareTo(b) == 0;
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  private static boolean absoluteHttp(URI uri) {
    String scheme = uri.getScheme();
    return uri.isAbsolute()
        && uri.getHost() != null
        && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
  }

  private static <T> Result<T> fail(String field, String rule) {
    return Result.failure(JobPostingErrors.validation(field, rule));
  }
}
