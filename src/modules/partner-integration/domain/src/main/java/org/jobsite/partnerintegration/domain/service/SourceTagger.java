package org.jobsite.partnerintegration.domain.service;

import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.partnerintegration.domain.model.Attempt;
import org.jobsite.partnerintegration.domain.model.ExternalJobRef;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.SourceAttribution;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.TaggedJob;

/**
 * Adds the source attribution and the external reference (INV-BC08-07): {@code sourceName} is the
 * host of the partner website without {@code www.}, the backlink is the job URL, and a blank hiring
 * organization falls back to the source name.
 */
public final class SourceTagger {

  public Attempt<TaggedJob> tag(PartnerJobSite partner, CanonicalJobPosting job) {
    String identifier = job.identifier();
    if (identifier == null || identifier.isBlank()) {
      return Attempt.rejected(
          PartnerIntegrationErrors.IDENTIFIER_MISSING,
          StandardField.IDENTIFIER.name(),
          "IDENTIFIER: the job has no identifier");
    }
    if (identifier.length() > ExternalJobRef.MAX_LENGTH) {
      return Attempt.rejected(
          PartnerIntegrationErrors.TRANSFORM_FAILED,
          StandardField.IDENTIFIER.name(),
          "IDENTIFIER: the identifier is too long");
    }
    if (job.url() == null) {
      return Attempt.rejected(
          PartnerIntegrationErrors.BACKLINK_MISSING,
          StandardField.URL.name(),
          "URL: the job has no link back to the partner site");
    }
    String sourceName = partner.website().host();
    CanonicalJobPosting tagged = withHiringOrganization(job, sourceName);
    return Attempt.ok(
        new TaggedJob(
            tagged, new SourceAttribution(sourceName, job.url()), new ExternalJobRef(identifier)));
  }

  private static CanonicalJobPosting withHiringOrganization(
      CanonicalJobPosting j, String sourceName) {
    if (j.hiringOrganizationName() != null && !j.hiringOrganizationName().isBlank()) {
      return j;
    }
    return new CanonicalJobPosting(
        j.title(),
        j.description(),
        j.inLanguage(),
        j.datePosted(),
        j.validThrough(),
        j.employmentType(),
        sourceName,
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
        j.identifier());
  }
}
