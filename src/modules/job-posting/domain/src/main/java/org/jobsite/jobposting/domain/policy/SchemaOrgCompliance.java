package org.jobsite.jobposting.domain.policy;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;

/** The Schema.org required set of package §7 (G-XQ-38). Pure; the same check for both sources. */
public final class SchemaOrgCompliance {

  /** Schema.org {@code EmploymentType} values. */
  static final Set<String> EMPLOYMENT_TYPES =
      Set.of(
          "FULL_TIME",
          "PART_TIME",
          "CONTRACTOR",
          "TEMPORARY",
          "INTERN",
          "VOLUNTEER",
          "PER_DIEM",
          "OTHER");

  public static final String TELECOMMUTE = "TELECOMMUTE";
  static final int MAX_TITLE = 200;
  static final int MAX_DESCRIPTION = 10_000;
  static final int MAX_IDENTIFIER = 255;

  public ComplianceResult check(CanonicalJobPosting job, ComplianceContext context) {
    List<ComplianceViolation> out = new ArrayList<>();
    if (blank(job.title()) || job.title().length() > MAX_TITLE) {
      out.add(violation("title", "REQUIRED_TEXT", "title must be 1..200 characters"));
    }
    if (blank(job.description()) || job.description().length() > MAX_DESCRIPTION) {
      out.add(violation("description", "REQUIRED_TEXT", "description must be 1..10000 characters"));
    }
    if (job.datePosted() == null) {
      out.add(violation("datePosted", "REQUIRED", "datePosted is required"));
    }
    if (job.validThrough() == null) {
      out.add(violation("validThrough", "REQUIRED", "validThrough is required"));
    } else if (job.datePosted() != null && !job.validThrough().isAfter(job.datePosted())) {
      out.add(violation("validThrough", "AFTER_DATE_POSTED", "validThrough must be after datePosted"));
    }
    if (job.employmentType().isEmpty()
        || !EMPLOYMENT_TYPES.containsAll(job.employmentType())) {
      out.add(
          violation(
              "employmentType",
              "SCHEMA_ORG_EMPLOYMENT_TYPE",
              "employmentType needs at least one Schema.org value"));
    }
    boolean telecommute = TELECOMMUTE.equals(job.jobLocationType());
    boolean located =
        job.jobLocation() != null && !blank(job.jobLocation().governorate());
    if (!located && !telecommute) {
      out.add(
          violation(
              "jobLocation",
              "LOCATION_OR_TELECOMMUTE",
              "jobLocation or jobLocationType TELECOMMUTE is required"));
    }
    if (context == ComplianceContext.PARTNER_SOURCE) {
      if (blank(job.hiringOrganizationName())) {
        out.add(
            violation(
                "hiringOrganizationName", "REQUIRED_TEXT", "hiringOrganizationName is required"));
      }
      if (!absoluteHttp(job.url())) {
        out.add(violation("url", "ABSOLUTE_HTTP_URL", "url must be an absolute http(s) URL"));
      }
      if (blank(job.identifier()) || job.identifier().length() > MAX_IDENTIFIER) {
        out.add(violation("identifier", "REQUIRED_TEXT", "identifier must be 1..255 characters"));
      }
    }
    return ComplianceResult.of(out);
  }

  private static ComplianceViolation violation(String field, String rule, String message) {
    return new ComplianceViolation(field, rule, message);
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  private static boolean absoluteHttp(URI url) {
    if (url == null || url.getScheme() == null || url.getHost() == null) {
      return false;
    }
    String scheme = url.getScheme().toLowerCase(Locale.ROOT);
    return scheme.equals("http") || scheme.equals("https");
  }
}
