package org.jobsite.jobposting.acceptance.support;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.jobposting.domain.model.CodeType;
import org.jobsite.jobposting.domain.model.EmployerSource;
import org.jobsite.jobposting.domain.model.ExternalJobRef;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingPage;
import org.jobsite.jobposting.domain.model.JobPostingSearch;
import org.jobsite.jobposting.domain.model.JobPostingStatus;
import org.jobsite.jobposting.domain.model.PartnerSource;
import org.jobsite.jobposting.domain.model.RequiredSkill;
import org.jobsite.jobposting.domain.model.SourceType;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;

/**
 * Fake {@link JobPostingRepository} (Foundations §10.3): a map by id that mirrors the database
 * guard {@code uq_job_posting_partner_ref} (INV-14). It stores references and is NOT rolled back by
 * a failed send (K-41): fault injection therefore throws on a read, before the handler mutates
 * anything.
 *
 * <p>Unit spy (T-BC07-A12, plan S9): {@link UnitTrackingBus} opens a tracked unit around every
 * top-level send it forwards; each {@link #save}/{@link #add} is recorded in the open unit, so a
 * test sees which postings were written per transaction.
 */
public final class InMemoryJobPostingRepository implements JobPostingRepository {

  /** The postings written inside one tracked unit (one top-level send). */
  public record Unit(String label, List<JobPostingId> written) {}

  private final Map<JobPostingId, JobPosting> byId = new LinkedHashMap<>();
  private final Map<JobPostingId, Integer> throwOnFind = new HashMap<>();
  private final Set<JobPostingId> unreachable = new HashSet<>();
  private final List<Unit> units = new ArrayList<>();
  private Unit openUnit;
  private Error nextSaveFailure;

  @Override
  public synchronized Result<Void> add(JobPosting posting) {
    Objects.requireNonNull(posting, "posting");
    if (posting.source() instanceof PartnerSource p
        && findByPartnerRef(p.partnerId(), p.externalJobRef()).isPresent()) {
      throw new IllegalStateException(
          "simulated: duplicate key value violates unique constraint uq_job_posting_partner_ref");
    }
    byId.put(posting.id(), posting);
    written(posting.id());
    return Result.success();
  }

  @Override
  public synchronized Result<Void> save(JobPosting posting) {
    Objects.requireNonNull(posting, "posting");
    guard(posting.id());
    if (nextSaveFailure != null) {
      Error e = nextSaveFailure;
      nextSaveFailure = null;
      return Result.failure(e);
    }
    byId.put(posting.id(), posting);
    written(posting.id());
    return Result.success();
  }

  @Override
  public synchronized Optional<JobPosting> findById(JobPostingId id) {
    guard(id);
    Integer n = throwOnFind.get(id);
    if (n != null && n > 0) {
      throwOnFind.put(id, n - 1);
      throw new IllegalStateException("simulated: job posting store failure for " + id.value());
    }
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public synchronized Optional<JobPosting> findByPartnerRef(
      PartnerId partnerId, ExternalJobRef ref) {
    return byId.values().stream()
        .filter(p ->
            p.source() instanceof PartnerSource s
                && s.partnerId().equals(partnerId)
                && s.externalJobRef().equals(ref))
        .findFirst();
  }

  @Override
  public synchronized List<JobPostingId> findActiveIdsByEmployer(EmployerId employerId) {
    return byId.values().stream()
        .filter(p -> p.status() == JobPostingStatus.ACTIVE)
        .filter(p -> p.source() instanceof EmployerSource s && s.employerId().equals(employerId))
        .map(JobPosting::id)
        .toList();
  }

  @Override
  public synchronized List<JobPostingId> findExpiryDue(LocalDate today, int limit) {
    return byId.values().stream()
        .filter(p -> p.status() == JobPostingStatus.ACTIVE)
        .filter(p -> p.deadline().autoClose() && p.deadline().date().isBefore(today))
        .sorted(Comparator.comparing((JobPosting p) -> p.deadline().date()))
        .limit(limit)
        .map(JobPosting::id)
        .toList();
  }

  @Override
  public synchronized List<JobPostingId> findUsingCodes(CodeType type, Set<String> codes) {
    return byId.values().stream()
        .filter(p -> p.status() != JobPostingStatus.ARCHIVED)
        .filter(p ->
            switch (type) {
              case SKILL ->
                  p.requiredSkills().stream()
                      .map(RequiredSkill::code)
                      .anyMatch(c -> codes.contains(c.value()));
              case OCCUPATION -> p.occupation() != null && codes.contains(p.occupation().value());
            })
        .map(JobPosting::id)
        .toList();
  }

  @Override
  public synchronized JobPostingPage search(JobPostingSearch search, int page, int size) {
    List<JobPosting> matching =
        byId.values().stream()
            .filter(p ->
                search.statuses() == null
                    || search.statuses().isEmpty()
                    || search.statuses().contains(p.status()))
            .filter(p -> search.source() == null || sourceOf(p) == search.source())
            .filter(p ->
                search.employerId() == null
                    || (p.source() instanceof EmployerSource s
                        && s.employerId().equals(search.employerId())))
            .sorted(
                Comparator.comparing(
                        JobPosting::publishedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(p -> p.id().value()))
            .toList();
    int from = Math.min(page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    return new JobPostingPage(List.copyOf(matching.subList(from, to)), matching.size());
  }

  @Override
  public synchronized List<JobPosting> findPublishedBetween(Instant from, Instant to) {
    return byId.values().stream()
        .filter(p ->
            p.publishedAt() != null
                && !p.publishedAt().isBefore(from)
                && p.publishedAt().isBefore(to))
        .toList();
  }

  private static SourceType sourceOf(JobPosting p) {
    return p.source() instanceof PartnerSource ? SourceType.PARTNER : SourceType.EMPLOYER;
  }

  private void guard(JobPostingId id) {
    if (unreachable.contains(id)) {
      throw new IllegalStateException("simulated: job posting store unreachable for " + id.value());
    }
  }

  private void written(JobPostingId id) {
    if (openUnit != null) {
      openUnit.written().add(id);
    }
  }

  // ------------------------------------------------------------------ test controls

  /** The next {@link #save} returns this failure (e.g. a lost optimistic-lock race). */
  public synchronized void failNextSave(Error error) {
    this.nextSaveFailure = Objects.requireNonNull(error);
  }

  /** The next {@code times} reads of {@code id} throw (a transient store failure, T-BC07-A27). */
  public synchronized void throwOnFind(JobPostingId id, int times) {
    throwOnFind.put(id, times);
  }

  /** Every read and write of {@code id} throws until {@link #reachable} (T-BC07-A28). */
  public synchronized void unreachable(JobPostingId id) {
    unreachable.add(id);
  }

  public synchronized void reachable(JobPostingId id) {
    unreachable.remove(id);
  }

  synchronized void beginUnit(String label) {
    if (openUnit != null) {
      throw new IllegalStateException("tracked units do not nest: " + openUnit.label());
    }
    openUnit = new Unit(label, new ArrayList<>());
  }

  synchronized void endUnit() {
    if (openUnit != null) {
      units.add(new Unit(openUnit.label(), List.copyOf(openUnit.written())));
      openUnit = null;
    }
  }

  /** Every tracked unit so far with the postings it wrote, in order. */
  public synchronized List<Unit> units() {
    return List.copyOf(units);
  }

  public synchronized void clearUnits() {
    units.clear();
  }

  /** Read-back without fault injection (Foundations §10.3). */
  public synchronized JobPosting get(JobPostingId id) {
    JobPosting p = byId.get(id);
    if (p == null) {
      throw new AssertionError("no job posting " + id);
    }
    return p;
  }

  public synchronized int count() {
    return byId.size();
  }
}
