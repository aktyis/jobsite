package org.jobsite.buildingblocks.sharedkernel.schemaorg;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A job posting in the Schema.org {@code JobPosting} shape (Foundations §5.2.1, G-XQ-04, XR-04).
 * BC-08 translates partner rows to it and carries it in {@code JobImportedFromPartner} (#35); BC-07
 * maps its aggregate to it and owns the compliance rules ({@code JobPostingSchemaCompliance}).
 *
 * <p>K-08: no business validation; {@code employmentType} and {@code skills} are defensive,
 * unmodifiable copies ({@code null} becomes an empty list, {@code null} elements are dropped);
 * value equality.
 *
 * @param title job title
 * @param description description
 * @param inLanguage language of the posting
 * @param datePosted posting date
 * @param validThrough last day the posting is valid
 * @param employmentType Schema.org employment types (ContractType mapping G-XQ-38)
 * @param hiringOrganizationName nullable for employer source (resolved at render time)
 * @param jobLocation nullable when {@code jobLocationType = "TELECOMMUTE"}
 * @param jobLocationType {@code null} or {@code "TELECOMMUTE"}
 * @param occupationalCategory OccupationCode value, nullable for partner source
 * @param skills SkillCode values
 * @param educationRequirements EducationLevel code, nullable
 * @param experienceMinYears minimum years, nullable
 * @param experienceMaxYears maximum years, nullable
 * @param baseSalaryMin minimum salary, nullable
 * @param baseSalaryMax maximum salary, nullable
 * @param salaryCurrency ISO currency code, nullable
 * @param totalJobOpenings number of openings, nullable
 * @param url backlink for partner jobs
 * @param identifier externalJobRef for partner jobs
 */
public record CanonicalJobPosting(
    String title,
    String description,
    Language inLanguage,
    LocalDate datePosted,
    LocalDate validThrough,
    List<String> employmentType,
    String hiringOrganizationName,
    CanonicalLocation jobLocation,
    String jobLocationType,
    String occupationalCategory,
    List<String> skills,
    String educationRequirements,
    Integer experienceMinYears,
    Integer experienceMaxYears,
    BigDecimal baseSalaryMin,
    BigDecimal baseSalaryMax,
    String salaryCurrency,
    Integer totalJobOpenings,
    URI url,
    String identifier) {

  /** Copies the list components (K-08); null elements are dropped (untrusted partner rows). */
  public CanonicalJobPosting {
    employmentType = copy(employmentType);
    skills = copy(skills);
  }

  private static List<String> copy(List<String> values) {
    return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
  }
}
