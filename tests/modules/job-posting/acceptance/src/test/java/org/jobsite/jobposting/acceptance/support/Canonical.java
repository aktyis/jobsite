package org.jobsite.jobposting.acceptance.support;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;

/**
 * Builder of partner canonical jobs (kernel {@code schemaorg} Published Language, G-XQ-04). {@link
 * #compliant} fills exactly the PARTNER_SOURCE required set of package §7 (G-XQ-38) and leaves the
 * structured fields empty (G-XQ-39); tests change one component at a time.
 */
public final class Canonical {

  public String title = "Accountant";
  public String description = "Keep the books of a growing trading company.";
  public Language inLanguage = Language.EN;
  public LocalDate datePosted;
  public LocalDate validThrough;
  public List<String> employmentType = List.of("FULL_TIME");
  public String hiringOrganizationName = "Partner Trading Co";
  public CanonicalLocation jobLocation =
      new CanonicalLocation(FakeTaxonomyCodeChecker.HEBRON, FakeTaxonomyCodeChecker.DURA);
  public String jobLocationType = null;
  public String occupationalCategory = null;
  public List<String> skills = List.of();
  public String educationRequirements = null;
  public Integer experienceMinYears = null;
  public Integer experienceMaxYears = null;
  public BigDecimal baseSalaryMin = null;
  public BigDecimal baseSalaryMax = null;
  public String salaryCurrency = null;
  public Integer totalJobOpenings = null;
  public URI url;
  public String identifier;

  private Canonical(String ref, LocalDate today) {
    this.identifier = ref;
    this.url = URI.create("https://samplejobsite.ps/jobs/" + ref);
    this.datePosted = today;
    this.validThrough = today.plusDays(30);
  }

  /** A compliant partner job for {@code ref}, posted today, valid for 30 days. */
  public static Canonical compliant(String ref, LocalDate today) {
    return new Canonical(ref, today);
  }

  public Canonical title(String v) {
    title = v;
    return this;
  }

  public Canonical validThrough(LocalDate v) {
    validThrough = v;
    return this;
  }

  public Canonical url(URI v) {
    url = v;
    return this;
  }

  public Canonical employmentType(String... v) {
    employmentType = List.of(v);
    return this;
  }

  public Canonical structured(String occupation, String education, String... skillCodes) {
    occupationalCategory = occupation;
    educationRequirements = education;
    skills = List.of(skillCodes);
    return this;
  }

  public Canonical telecommute() {
    jobLocation = null;
    jobLocationType = "TELECOMMUTE";
    return this;
  }

  public CanonicalJobPosting build() {
    return new CanonicalJobPosting(
        title,
        description,
        inLanguage,
        datePosted,
        validThrough,
        employmentType,
        hiringOrganizationName,
        jobLocation,
        jobLocationType,
        occupationalCategory,
        skills,
        educationRequirements,
        experienceMinYears,
        experienceMaxYears,
        baseSalaryMin,
        baseSalaryMax,
        salaryCurrency,
        totalJobOpenings,
        url,
        identifier);
  }
}
