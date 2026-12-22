package org.jobsite.jobposting.domain.model;

import static org.jobsite.jobposting.domain.model.JobPostingErrors.invalidTransition;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.domain.event.JobPostingEvent;
import org.jobsite.jobposting.domain.policy.ComplianceContext;
import org.jobsite.jobposting.domain.policy.ComplianceResult;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;

/**
 * Aggregate root of BC-07 (package §5.1). Every method validates completely before it changes
 * anything and records its domain events only after all checks passed. Order of checks: {@code
 * SUSPENDED_LOCKED} (owner commands only), the transition, then field, deadline, compliance and
 * taxonomy rules (plan S0). Ownership is the application's check ({@link #isOwnedBy}).
 */
public final class JobPosting extends AggregateRoot<JobPostingId> {

  /** The platform zone (BC07-Q08) in which "date posted" is read from {@code publishedAt}. */
  public static final ZoneId PLATFORM_ZONE = ZoneId.of("Asia/Hebron");

  private PostingSource source;
  private JobPostingContent content;
  private JobPostingStatus status;
  private Instant publishedAt;
  private final List<StatusHistoryEntry> history;
  private final Set<RetiredCodeFlag> flagged;

  private JobPosting(
      JobPostingId id,
      long version,
      PostingSource source,
      JobPostingContent content,
      JobPostingStatus status,
      Instant publishedAt,
      List<StatusHistoryEntry> history,
      Set<RetiredCodeFlag> flagged) {
    super(id, version);
    this.source = Objects.requireNonNull(source, "source");
    this.content = Objects.requireNonNull(content, "content");
    this.status = Objects.requireNonNull(status, "status");
    this.publishedAt = publishedAt;
    this.history = new ArrayList<>(history);
    this.flagged = new LinkedHashSet<>(flagged);
  }

  // ------------------------------------------------------------------ creation

  /** A new employer posting in DRAFT; history {@code null -> DRAFT}. No event. */
  public static JobPosting newDraft(
      JobPostingId id,
      EmployerSource source,
      JobPostingContent content,
      StatusActor actor,
      Instant now) {
    JobPosting p =
        new JobPosting(id, 0L, source, content, JobPostingStatus.DRAFT, null, List.of(), Set.of());
    p.record(null, JobPostingStatus.DRAFT, now, actor, null, null);
    return p;
  }

  /** A new partner posting, ACTIVE at once (history {@code null -> ACTIVE}); announces #22. */
  public static JobPosting newImported(
      JobPostingId id,
      PartnerSource source,
      JobPostingContent content,
      StatusActor actor,
      Instant now) {
    JobPosting p =
        new JobPosting(id, 0L, source, content, JobPostingStatus.ACTIVE, now, List.of(), Set.of());
    p.record(null, JobPostingStatus.ACTIVE, now, actor, null, null);
    p.announcePublished(now);
    return p;
  }

  /** Rebuilds a persisted aggregate; nothing is validated or recorded (P3-BC07-S1). */
  public static JobPosting restore(
      JobPostingId id,
      long version,
      PostingSource source,
      JobPostingContent content,
      JobPostingStatus status,
      Instant publishedAt,
      List<StatusHistoryEntry> history,
      Set<RetiredCodeFlag> flagged) {
    return new JobPosting(id, version, source, content, status, publishedAt, history, flagged);
  }

  // ------------------------------------------------------------------ owner commands

  public Result<Void> publish(
      StatusActor actor,
      Instant now,
      LocalDate today,
      SchemaOrgCompliance spec,
      TaxonomyCodeChecker checker) {
    if (status != JobPostingStatus.DRAFT) {
      return Result.failure(invalidTransition(status, "publish"));
    }
    return activate(content, actor, now, today, today, spec, checker, now);
  }

  /** Edit of the form; returns the {@code changedFields} (empty when nothing differs). */
  public Result<List<String>> edit(
      JobPostingDetails details,
      StatusActor actor,
      Instant now,
      SchemaOrgCompliance spec,
      TaxonomyCodeChecker checker) {
    Result<Void> open = openForOwner("edit");
    if (open.isFailure()) {
      return Result.failure(open.error());
    }
    Result<JobPostingContent> parsed = JobPostingContent.fromDetails(details, checker);
    if (parsed.isFailure()) {
      return Result.failure(parsed.error());
    }
    JobPostingContent next = parsed.value();
    if (status == JobPostingStatus.ACTIVE || status == JobPostingStatus.PAUSED) {
      Result<Void> compliant = compliance(next, datePosted(), spec);
      if (compliant.isFailure()) {
        return Result.failure(compliant.error());
      }
    }
    List<String> changed = content.changedFields(next);
    content = next;
    if (status == JobPostingStatus.ACTIVE && !changed.isEmpty()) {
      raise(new JobPostingEvent.Updated(id(), changed, now));
    }
    return Result.success(changed);
  }

  public Result<Void> extendDeadline(LocalDate newDate, StatusActor actor, Instant now) {
    Result<Void> open = openForOwner("extend the deadline of");
    if (open.isFailure()) {
      return open;
    }
    if (status == JobPostingStatus.EXPIRED) {
      return Result.failure(invalidTransition(status, "extend the deadline of"));
    }
    if (newDate == null) {
      return Result.failure(JobPostingErrors.validation("deadline", "is required"));
    }
    if (!newDate.isAfter(content.deadline().date())) {
      return Result.failure(JobPostingErrors.deadlineNotLater());
    }
    content =
        content.withDeadline(new ApplicationDeadline(newDate, content.deadline().autoClose()));
    if (status == JobPostingStatus.ACTIVE || status == JobPostingStatus.PAUSED) {
      raise(new JobPostingEvent.DeadlineExtended(id(), newDate, now));
    }
    return Result.success();
  }

  public Result<Void> changeVisibility(
      VisibilityType type, String audience, StatusActor actor, Instant now) {
    Result<Void> open = openForOwner("change the visibility of");
    if (open.isFailure()) {
      return open;
    }
    Result<PostingVisibility> next = JobPostingContent.visibility(type, audience);
    if (next.isFailure()) {
      return Result.failure(next.error());
    }
    content = content.withVisibility(next.value());
    if (status == JobPostingStatus.ACTIVE) {
      raise(new JobPostingEvent.Updated(id(), List.of("visibility"), now));
    }
    return Result.success();
  }

  public Result<Void> pause(StatusActor actor, Instant now) {
    if (status != JobPostingStatus.ACTIVE) {
      return Result.failure(invalidTransition(status, "pause"));
    }
    toPaused(actor, now, null);
    return Result.success();
  }

  public Result<Void> resume(
      StatusActor actor, Instant now, LocalDate today, SchemaOrgCompliance spec) {
    if (status == JobPostingStatus.SUSPENDED) {
      return Result.failure(JobPostingErrors.suspendedLocked());
    }
    if (status != JobPostingStatus.PAUSED) {
      return Result.failure(invalidTransition(status, "resume"));
    }
    Result<Void> compliant = compliance(content, datePosted(), spec);
    if (compliant.isFailure()) {
      return compliant;
    }
    record(status, JobPostingStatus.ACTIVE, now, actor, null, null);
    status = JobPostingStatus.ACTIVE;
    announcePublished(now);
    return Result.success();
  }

  /** Renew an EXPIRED posting with a future deadline (INV-BC07-04); announces #22. */
  public Result<Void> renew(
      LocalDate newDeadline,
      boolean autoClose,
      StatusActor actor,
      Instant now,
      LocalDate today,
      SchemaOrgCompliance spec,
      TaxonomyCodeChecker checker) {
    if (status != JobPostingStatus.EXPIRED) {
      return Result.failure(invalidTransition(status, "renew"));
    }
    if (newDeadline == null || !newDeadline.isAfter(today)) {
      return Result.failure(JobPostingErrors.deadlineNotInFuture());
    }
    return activate(
        content.withDeadline(new ApplicationDeadline(newDeadline, autoClose)),
        actor,
        now,
        today,
        datePosted(),
        spec,
        checker,
        publishedAt);
  }

  public Result<Void> archive(StatusActor actor, Instant now) {
    Result<Void> open = openForOwner("archive");
    if (open.isFailure()) {
      return open;
    }
    record(status, JobPostingStatus.ARCHIVED, now, actor, null, null);
    status = JobPostingStatus.ARCHIVED;
    raise(new JobPostingEvent.Archived(id(), now));
    return Result.success();
  }

  // ------------------------------------------------------------------ system and admin

  /** SYSTEM: ACTIVE, autoClose and the deadline date before {@code today} (INV-BC07-04 family). */
  public Result<Void> expire(Instant now, LocalDate today) {
    if (status != JobPostingStatus.ACTIVE) {
      return Result.failure(invalidTransition(status, "expire"));
    }
    if (!content.deadline().autoClose() || !content.deadline().date().isBefore(today)) {
      return Result.failure(JobPostingErrors.deadlineNotPassed());
    }
    record(status, JobPostingStatus.EXPIRED, now, StatusActor.system(), null, null);
    status = JobPostingStatus.EXPIRED;
    raise(new JobPostingEvent.Expired(id(), now));
    return Result.success();
  }

  /** SAGA-DC-1: pauses an ACTIVE posting, a no-op in every other status (idempotent). */
  public Result<Void> pauseBySystem(String reasonCode, Instant now) {
    if (status == JobPostingStatus.ACTIVE) {
      toPaused(StatusActor.system(), now, reasonCode);
    }
    return Result.success();
  }

  public Result<Void> suspend(AdminId admin, String reasonCode, String note, Instant now) {
    if (reasonCode == null || reasonCode.isBlank()) {
      return Result.failure(JobPostingErrors.reasonRequired());
    }
    if (status != JobPostingStatus.ACTIVE && status != JobPostingStatus.PAUSED) {
      return Result.failure(invalidTransition(status, "suspend"));
    }
    record(status, JobPostingStatus.SUSPENDED, now, StatusActor.admin(admin), reasonCode, note);
    status = JobPostingStatus.SUSPENDED;
    raise(new JobPostingEvent.Suspended(id(), reasonCode, admin, now));
    return Result.success();
  }

  /** No compliance re-check (Q-BC07-P23); announces #22 with the first publication time. */
  public Result<Void> reinstate(AdminId admin, Instant now) {
    if (status != JobPostingStatus.SUSPENDED) {
      return Result.failure(invalidTransition(status, "reinstate"));
    }
    record(status, JobPostingStatus.ACTIVE, now, StatusActor.admin(admin), null, null);
    status = JobPostingStatus.ACTIVE;
    announcePublished(now);
    return Result.success();
  }

  /** Remove is only possible from SUSPENDED (G-XQ-42). */
  public Result<Void> remove(AdminId admin, String reason, Instant now) {
    if (reason == null || reason.isBlank()) {
      return Result.failure(JobPostingErrors.reasonRequired());
    }
    if (status != JobPostingStatus.SUSPENDED) {
      return Result.failure(invalidTransition(status, "remove"));
    }
    record(status, JobPostingStatus.ARCHIVED, now, StatusActor.admin(admin), reason.trim(), null);
    status = JobPostingStatus.ARCHIVED;
    raise(new JobPostingEvent.Archived(id(), now));
    return Result.success();
  }

  /** Flags retired codes the posting still carries (set semantics, no event); true if new. */
  public boolean flagRetiredCodes(Set<RetiredCodeFlag> retired) {
    return flagged.addAll(retired);
  }

  /**
   * Partner re-import of a known reference (G-XQ-40). ARCHIVED is refused, EXPIRED with a future
   * deadline is renewed (#22), ACTIVE announces #23 if a field changed, the rest update silently.
   */
  public Result<PartnerUpdateOutcome> applyPartnerUpdate(
      JobPostingContent next, SourceAttribution attribution, Instant now, LocalDate today) {
    if (!(source instanceof PartnerSource current)) {
      return Result.failure(JobPostingErrors.notOwner());
    }
    ReimportDecision decision = PartnerReimportPolicy.decide(status, next.deadline().date(), today);
    if (decision == ReimportDecision.REJECT) {
      return Result.failure(JobPostingErrors.partnerPostingArchived());
    }
    List<String> changed = new ArrayList<>(content.changedFields(next));
    boolean attributionChanged = !current.attribution().equals(attribution);
    if (attributionChanged) {
      changed.add("sourceAttribution");
    }
    boolean differs = attributionChanged || !content.sameAs(next);
    content = next;
    source = new PartnerSource(current.partnerId(), current.externalJobRef(), attribution);
    switch (decision) {
      case UPDATE_WITH_EVENT -> {
        if (!changed.isEmpty()) {
          raise(new JobPostingEvent.Updated(id(), changed, now));
        }
      }
      case RENEW -> {
        StatusActor actor = StatusActor.partnerImport(current.partnerId());
        record(status, JobPostingStatus.ACTIVE, now, actor, null, null);
        status = JobPostingStatus.ACTIVE;
        announcePublished(now);
        differs = true;
      }
      default -> {
        // UPDATE_SILENT: no status change, no event
      }
    }
    return Result.success(new PartnerUpdateOutcome(decision, differs));
  }

  // ------------------------------------------------------------------ read

  /** True for an employer posting of {@code employerId}; never for a partner posting. */
  public boolean isOwnedBy(org.jobsite.buildingblocks.sharedkernel.EmployerId employerId) {
    return source instanceof EmployerSource s && s.employerId().equals(employerId);
  }

  public PostingSource source() {
    return source;
  }

  public JobPostingContent content() {
    return content;
  }

  public JobPostingStatus status() {
    return status;
  }

  public Instant publishedAt() {
    return publishedAt;
  }

  public List<StatusHistoryEntry> statusHistory() {
    return List.copyOf(history);
  }

  public Set<RetiredCodeFlag> flaggedCodes() {
    return Set.copyOf(flagged);
  }

  public ApplicationDeadline deadline() {
    return content.deadline();
  }

  public Set<RequiredSkill> requiredSkills() {
    return content.requiredSkills();
  }

  public OccupationCode occupation() {
    return content.occupation();
  }

  public EducationLevel educationLevel() {
    return content.educationLevel();
  }

  public String title() {
    return content.title();
  }

  /** ACTIVE and PUBLIC (the BC-09/12 search precondition). */
  public boolean isSearchable() {
    return status == JobPostingStatus.ACTIVE
        && content.visibility().type() == VisibilityType.PUBLIC;
  }

  /** The date of the first publication in the platform zone; null while never published. */
  public LocalDate datePosted() {
    return publishedAt == null ? null : LocalDate.ofInstant(publishedAt, PLATFORM_ZONE);
  }

  /** The Published Language view (package §7 mapper), for compliance and JSON-LD. */
  public CanonicalJobPosting toCanonical() {
    return content.toCanonical(source, datePosted());
  }

  public Set<SkillCode> skillCodes() {
    Set<SkillCode> out = new LinkedHashSet<>();
    content.requiredSkills().forEach(s -> out.add(s.code()));
    return out;
  }

  // ------------------------------------------------------------------ internals

  private Result<Void> openForOwner(String action) {
    if (status == JobPostingStatus.SUSPENDED) {
      return Result.failure(JobPostingErrors.suspendedLocked());
    }
    if (status == JobPostingStatus.ARCHIVED) {
      return Result.failure(invalidTransition(status, action));
    }
    return Result.success();
  }

  /** Publish and renew: compliance and taxonomy on the candidate, then the move to ACTIVE. */
  private Result<Void> activate(
      JobPostingContent candidate,
      StatusActor actor,
      Instant now,
      LocalDate today,
      LocalDate datePosted,
      SchemaOrgCompliance spec,
      TaxonomyCodeChecker checker,
      Instant announcedPublishedAt) {
    if (!candidate.deadline().date().isAfter(today)) {
      return Result.failure(JobPostingErrors.deadlineNotInFuture());
    }
    Result<Void> compliant = compliance(candidate, datePosted, spec);
    if (compliant.isFailure()) {
      return compliant;
    }
    Result<Void> active = checkActiveCodes(candidate, checker);
    if (active.isFailure()) {
      return active;
    }
    content = candidate;
    record(status, JobPostingStatus.ACTIVE, now, actor, null, null);
    status = JobPostingStatus.ACTIVE;
    if (publishedAt == null) {
      publishedAt = announcedPublishedAt;
    }
    announcePublished(now);
    return Result.success();
  }

  private Result<Void> compliance(
      JobPostingContent candidate, LocalDate datePosted, SchemaOrgCompliance spec) {
    ComplianceResult r =
        spec.check(candidate.toCanonical(source, datePosted), ComplianceContext.EMPLOYER_SOURCE);
    return r.compliant()
        ? Result.success()
        : Result.failure(JobPostingErrors.noncompliant(r.fields()));
  }

  private static Result<Void> checkActiveCodes(JobPostingContent c, TaxonomyCodeChecker checker) {
    Set<SkillCode> codes = new LinkedHashSet<>();
    c.requiredSkills().forEach(s -> codes.add(s.code()));
    boolean inactiveSkill = !codes.isEmpty() && !checker.inactiveSkillCodes(codes).isEmpty();
    boolean inactiveOccupation =
        c.occupation() != null && !checker.isActiveOccupation(c.occupation());
    if (inactiveSkill || inactiveOccupation) {
      return Result.failure(JobPostingErrors.inactiveTaxonomyCode());
    }
    return JobPostingContent.checkLanguageLevels(c.languageRequirements(), checker);
  }

  private void toPaused(StatusActor actor, Instant now, String reason) {
    record(status, JobPostingStatus.PAUSED, now, actor, reason, null);
    status = JobPostingStatus.PAUSED;
    raise(new JobPostingEvent.Paused(id(), now));
  }

  private void announcePublished(Instant now) {
    raise(
        new JobPostingEvent.Published(
            id(),
            source instanceof EmployerSource s ? s.employerId() : null,
            source.type(),
            publishedAt,
            content.deadline().date(),
            now));
  }

  private void record(
      JobPostingStatus from,
      JobPostingStatus to,
      Instant now,
      StatusActor actor,
      String reason,
      String note) {
    history.add(
        new StatusHistoryEntry(
            history.size() + 1, from, to, now, actor.type(), actor.actorId(), reason, note));
  }
}
