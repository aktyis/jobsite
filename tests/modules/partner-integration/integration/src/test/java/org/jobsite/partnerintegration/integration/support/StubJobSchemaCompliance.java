package org.jobsite.partnerintegration.integration.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;
import org.jobsite.jobposting.contracts.api.ComplianceViolationView;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.contracts.api.StandardFieldView;
import org.jobsite.jobposting.contracts.api.StandardJobSchemaView;

/**
 * Test stand-in for BC-07 {@link JobPostingSchemaCompliance} (slice plan rule 12, XR-46): one
 * {@link StandardFieldView} per {@code CanonicalJobPosting} component (20 properties, names equal to
 * the component names, package App. C-3) with the G-XQ-38 partner required set; {@code check} applies
 * the partner rules BC-07 will apply (required values present, {@code validThrough} not before
 * {@code datePosted}) and reports violations with the component name as field.
 */
public final class StubJobSchemaCompliance implements JobPostingSchemaCompliance {

  /** The 20 {@code CanonicalJobPosting} component names, in record order. */
  public static final List<String> PROPERTIES =
      List.of(
          "title",
          "description",
          "inLanguage",
          "datePosted",
          "validThrough",
          "employmentType",
          "hiringOrganizationName",
          "jobLocation",
          "jobLocationType",
          "occupationalCategory",
          "skills",
          "educationRequirements",
          "experienceMinYears",
          "experienceMaxYears",
          "baseSalaryMin",
          "baseSalaryMax",
          "salaryCurrency",
          "totalJobOpenings",
          "url",
          "identifier");

  /** G-XQ-38 partner set as BC-07 flags it. */
  public static final Set<String> REQUIRED_FOR_PARTNER =
      Set.of(
          "title",
          "description",
          "datePosted",
          "validThrough",
          "employmentType",
          "hiringOrganizationName",
          "jobLocation",
          "url",
          "identifier");

  public static String descriptionEn(String property) {
    return "Standard field " + property;
  }

  public static String descriptionAr(String property) {
    return "الحقل القياسي " + property;
  }

  public static String schemaOrgProperty(String property) {
    return property.equals("jobLocation") ? "jobLocation.address.addressRegion" : property;
  }

  public static String validationRule(String property) {
    return "bc07:" + property;
  }

  @Override
  public ComplianceResultView check(CanonicalJobPosting job) {
    List<ComplianceViolationView> v = new ArrayList<>();
    if (job.title() == null || job.title().isBlank()) {
      v.add(new ComplianceViolationView("title", "REQUIRED", "title is required"));
    }
    if (job.validThrough() != null
        && job.datePosted() != null
        && job.validThrough().isBefore(job.datePosted())) {
      v.add(
          new ComplianceViolationView(
              "validThrough", "AFTER_DATE_POSTED", "validThrough must not be before datePosted"));
    }
    return new ComplianceResultView(v.isEmpty(), v);
  }

  @Override
  public StandardJobSchemaView standardSchema() {
    return new StandardJobSchemaView(
        PROPERTIES.stream()
            .map(p ->
                new StandardFieldView(
                    p,
                    schemaOrgProperty(p),
                    descriptionEn(p),
                    descriptionAr(p),
                    !p.equals("url") && !p.equals("identifier") && REQUIRED_FOR_PARTNER.contains(p),
                    REQUIRED_FOR_PARTNER.contains(p),
                    validationRule(p)))
            .toList());
  }
}
