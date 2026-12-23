package org.jobsite.jobposting.application.query;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.domain.model.EmployerSource;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.port.EmployerNamePort;

/** The Schema.org JobPosting JSON-LD tree of a posting (US-37 AC3); serialization is a port. */
final class JsonLdDocument {

  private JsonLdDocument() {}

  static Map<String, Object> of(JobPosting p, EmployerNamePort names) {
    CanonicalJobPosting job = p.toCanonical();
    Map<String, Object> doc = new LinkedHashMap<>();
    doc.put("@context", "https://schema.org");
    doc.put("@type", "JobPosting");
    doc.put("title", job.title());
    doc.put("description", job.description());
    if (job.inLanguage() != null) {
      doc.put("inLanguage", job.inLanguage().name().toLowerCase(java.util.Locale.ROOT));
    }
    doc.put("datePosted", job.datePosted().toString());
    doc.put("validThrough", job.validThrough().toString());
    doc.put("employmentType", job.employmentType());
    String organisation =
        p.source() instanceof EmployerSource s
            ? names.findCompanyName(s.employerId()).orElse(null)
            : job.hiringOrganizationName();
    if (organisation != null) {
      doc.put("hiringOrganization", Map.of("@type", "Organization", "name", organisation));
    }
    if (job.jobLocation() != null) {
      Map<String, Object> address = new LinkedHashMap<>();
      address.put("@type", "PostalAddress");
      address.put("addressRegion", job.jobLocation().governorate());
      if (job.jobLocation().locality() != null) {
        address.put("addressLocality", job.jobLocation().locality());
      }
      address.put("addressCountry", "PS");
      doc.put("jobLocation", Map.of("@type", "Place", "address", address));
    }
    if (job.jobLocationType() != null) {
      doc.put("jobLocationType", job.jobLocationType());
    }
    if (job.occupationalCategory() != null) {
      doc.put("occupationalCategory", job.occupationalCategory());
    }
    if (!job.skills().isEmpty()) {
      doc.put("skills", List.copyOf(job.skills()));
    }
    if (job.educationRequirements() != null) {
      doc.put("educationRequirements", job.educationRequirements());
    }
    if (job.baseSalaryMin() != null || job.baseSalaryMax() != null) {
      Map<String, Object> value = new LinkedHashMap<>();
      value.put("@type", "QuantitativeValue");
      if (job.baseSalaryMin() != null) {
        value.put("minValue", job.baseSalaryMin());
      }
      if (job.baseSalaryMax() != null) {
        value.put("maxValue", job.baseSalaryMax());
      }
      Map<String, Object> salary = new LinkedHashMap<>();
      salary.put("@type", "MonetaryAmount");
      salary.put("currency", job.salaryCurrency());
      salary.put("value", value);
      doc.put("baseSalary", salary);
    }
    if (job.totalJobOpenings() != null) {
      doc.put("totalJobOpenings", job.totalJobOpenings());
    }
    if (job.url() != null) {
      doc.put("url", job.url().toString());
    }
    if (job.identifier() != null) {
      doc.put(
          "identifier",
          Map.of("@type", "PropertyValue", "name", "externalJobRef", "value", job.identifier()));
    }
    return doc;
  }
}
