package org.jobsite.jobposting.application.command;

import java.net.URI;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.domain.model.ExternalJobRef;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingContent;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.model.JobPostingStatus;
import org.jobsite.jobposting.domain.model.PartnerUpdateOutcome;
import org.jobsite.jobposting.domain.model.SourceAttribution;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.service.JobPostingFactory;

/**
 * ImportFromPartner (#35, package §10): runs inside the subscriber's inbox transaction (KF-1, KF-5:
 * a subscriber never sends its own module's commands).
 */
public final class PartnerImportService {

  private final CommandDependencies d;
  private final JobPostingFactory factory = new JobPostingFactory();
  private final SchemaOrgCompliance spec = new SchemaOrgCompliance();

  public PartnerImportService(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  public Result<Void> importJob(
      PartnerId partnerId,
      String externalJobRef,
      CanonicalJobPosting job,
      URI sourceUrl,
      String sourceName) {
    if (externalJobRef == null
        || externalJobRef.isBlank()
        || externalJobRef.length() > 255
        || job == null) {
      return Result.failure(
          JobPostingErrors.validation("externalJobRef", "is required, at most 255 characters"));
    }
    URI backlink = sourceUrl != null ? sourceUrl : job.url();
    if (sourceName == null || sourceName.isBlank() || backlink == null) {
      return Result.failure(
          JobPostingErrors.validation("sourceAttribution", "needs a source name and a link"));
    }
    ExternalJobRef ref = new ExternalJobRef(externalJobRef);
    SourceAttribution attribution = new SourceAttribution(sourceName, backlink);
    CommandTime time = CommandTime.of(d.clock(), d.zone());
    JobPosting existing = d.postings().findByPartnerRef(partnerId, ref).orElse(null);
    if (existing == null) {
      Result<JobPosting> created =
          factory.fromPartnerImport(
              JobPostingId.newId(d.ids()),
              partnerId,
              ref,
              attribution,
              job,
              time.now(),
              time.today(),
              spec,
              d.taxonomy());
      if (created.isFailure()) {
        return Result.failure(created.error());
      }
      JobPosting posting = created.value();
      Result<Void> added = d.postings().add(posting);
      if (added.isSuccess()) {
        DomainEvents.publish(d.events(), posting);
      }
      return added;
    }
    if (existing.status() == JobPostingStatus.ARCHIVED) {
      return Result.failure(JobPostingErrors.partnerPostingArchived());
    }
    Result<JobPostingContent> content = factory.partnerContent(job, ref, spec, d.taxonomy());
    if (content.isFailure()) {
      return Result.failure(content.error());
    }
    Result<PartnerUpdateOutcome> outcome =
        existing.applyPartnerUpdate(content.value(), attribution, time.now(), time.today());
    if (outcome.isFailure()) {
      return Result.failure(outcome.error());
    }
    if (!outcome.value().changed()) {
      return Result.success();
    }
    Result<Void> saved = d.postings().save(existing);
    if (saved.isFailure()) {
      return retryable(saved);
    }
    DomainEvents.publish(d.events(), existing);
    return saved;
  }

  /** A lost optimistic lock is not a verdict on the advert: the inbox retries it (UNAVAILABLE). */
  private static Result<Void> retryable(Result<Void> failure) {
    org.jobsite.buildingblocks.domain.Error e = failure.error();
    if (!JobPostingErrors.CONCURRENT_MODIFICATION.equals(e.code())) {
      return failure;
    }
    return Result.failure(
        new org.jobsite.buildingblocks.domain.Error(
            e.code(), e.message(), org.jobsite.buildingblocks.domain.ErrorKind.UNAVAILABLE));
  }
}
