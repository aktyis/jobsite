package org.jobsite.jobposting.domain.service;

import java.time.Instant;
import java.time.LocalDate;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.domain.model.EmployerSource;
import org.jobsite.jobposting.domain.model.ExternalJobRef;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingContent;
import org.jobsite.jobposting.domain.model.JobPostingDetails;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.model.PartnerSource;
import org.jobsite.jobposting.domain.model.SourceAttribution;
import org.jobsite.jobposting.domain.model.StatusActor;
import org.jobsite.jobposting.domain.policy.ComplianceContext;
import org.jobsite.jobposting.domain.policy.ComplianceResult;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;

/** Creates new postings: an employer draft, or an ACTIVE partner posting (package §7). */
public final class JobPostingFactory {

  public Result<JobPosting> createDraft(
      JobPostingId id,
      EmployerId employerId,
      JobPostingDetails details,
      StatusActor actor,
      Instant now,
      TaxonomyCodeChecker checker) {
    return JobPostingContent.fromDetails(details, checker)
        .map(content ->
            JobPosting.newDraft(id, new EmployerSource(employerId), content, actor, now));
  }

  /**
   * The content of a partner's canonical job for a known or new reference: identifier matches the
   * reference, PARTNER_SOURCE compliance, active codes where present (Q-BC07-P22, G-XQ-39).
   */
  public Result<JobPostingContent> partnerContent(
      CanonicalJobPosting job,
      ExternalJobRef ref,
      SchemaOrgCompliance spec,
      TaxonomyCodeChecker checker) {
    ComplianceResult compliance = spec.check(job, ComplianceContext.PARTNER_SOURCE);
    if (!compliance.compliant()) {
      return Result.failure(JobPostingErrors.noncompliant(compliance.fields()));
    }
    if (!ref.value().equals(job.identifier())) {
      return Result.failure(
          JobPostingErrors.validation("identifier", "must equal the external job reference"));
    }
    return JobPostingContent.fromCanonical(job, checker);
  }

  /** A new partner posting: ACTIVE, history {@code null -> ACTIVE} by PARTNER_IMPORT; #22. */
  public Result<JobPosting> fromPartnerImport(
      JobPostingId id,
      PartnerId partnerId,
      ExternalJobRef ref,
      SourceAttribution attribution,
      CanonicalJobPosting job,
      Instant now,
      LocalDate today,
      SchemaOrgCompliance spec,
      TaxonomyCodeChecker checker) {
    Result<JobPostingContent> content = partnerContent(job, ref, spec, checker);
    if (content.isFailure()) {
      return Result.failure(content.error());
    }
    if (!content.value().deadline().date().isAfter(today)) {
      return Result.failure(JobPostingErrors.deadlineNotInFuture());
    }
    return Result.success(
        JobPosting.newImported(
            id,
            new PartnerSource(partnerId, ref, attribution),
            content.value(),
            StatusActor.partnerImport(partnerId),
            now));
  }
}
