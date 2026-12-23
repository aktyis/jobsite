package org.jobsite.jobdiscovery.application.testkit;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.model.IndexHit;
import org.jobsite.jobdiscovery.domain.model.IndexSearchResult;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.IndexSort;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;

/**
 * In-memory {@link JobListingIndex}. Mutations delegate to the {@link JobListingDocument} methods
 * (trace TS-8) so that the ordering guards are production code; {@code search} applies {@link
 * SpecEvaluator}. Records every spec it was asked for.
 */
public final class InMemoryJobListingIndex implements JobListingIndex, Snapshottable {

  private Map<JobPostingId, JobListingDocument> docs = new LinkedHashMap<>();
  private final List<IndexSearchSpec> specs = new ArrayList<>();
  private boolean down;

  /** While true every call throws (mutators) or answers a failure (search). */
  public void down(boolean value) {
    down = value;
  }

  public List<IndexSearchSpec> specs() {
    return List.copyOf(specs);
  }

  public IndexSearchSpec lastSpec() {
    return specs.get(specs.size() - 1);
  }

  public void clearSpecs() {
    specs.clear();
  }

  public int size() {
    return docs.size();
  }

  public List<JobListingDocument> all() {
    return List.copyOf(docs.values());
  }

  private void check() {
    if (down) {
      throw new IllegalStateException("index is down (test)");
    }
  }

  @Override
  public Optional<JobListingDocument> findById(JobPostingId id) {
    check();
    return Optional.ofNullable(docs.get(id));
  }

  @Override
  public List<JobListingDocument> findByIds(Collection<JobPostingId> ids) {
    check();
    return docs.values().stream()
        .filter(d -> ids.contains(d.jobPostingId()))
        .sorted(Comparator.comparing(d -> d.jobPostingId().value().toString()))
        .toList();
  }

  @Override
  public void upsert(JobListingDocument doc) {
    check();
    JobListingDocument stored = docs.get(doc.jobPostingId());
    docs.put(doc.jobPostingId(), stored == null ? doc : stored.applyIfNewer(doc));
  }

  @Override
  public boolean markStatus(JobPostingId id, String status, Instant eventAt) {
    check();
    JobListingDocument d = docs.get(id);
    if (d == null) {
      return false;
    }
    docs.put(id, d.markStatus(status, eventAt));
    return true;
  }

  @Override
  public boolean updateDeadline(JobPostingId id, LocalDate deadline, Instant eventAt) {
    check();
    JobListingDocument d = docs.get(id);
    if (d == null) {
      return false;
    }
    docs.put(id, d.withDeadline(deadline, eventAt));
    return true;
  }

  @Override
  public int updateByEmployer(
      EmployerId employer, EmployerListingInfo info, URI logoUrl, Instant eventAt) {
    check();
    int n = 0;
    for (JobListingDocument d : List.copyOf(docs.values())) {
      if (employer.equals(d.employerId())) {
        docs.put(d.jobPostingId(), d.withEmployer(info, logoUrl, eventAt));
        n++;
      }
    }
    return n;
  }

  @Override
  public int setBadgeByEmployer(EmployerId employer, boolean badge, Instant eventAt) {
    check();
    int n = 0;
    for (JobListingDocument d : List.copyOf(docs.values())) {
      if (employer.equals(d.employerId())) {
        docs.put(d.jobPostingId(), d.withBadge(badge, eventAt));
        n++;
      }
    }
    return n;
  }

  @Override
  public Result<IndexSearchResult> search(IndexSearchSpec spec) {
    specs.add(spec);
    if (down) {
      return Result.failure(Error.unavailable("TEST_INDEX_DOWN", "index is down (test)"));
    }
    List<IndexHit> matching =
        docs.values().stream()
            .filter(d -> SpecEvaluator.matches(d, spec.query()))
            .map(d -> new IndexHit(d, SpecEvaluator.score(d, spec.query())))
            .sorted(order(spec.sort()))
            .toList();
    int from = Math.min(spec.from(), matching.size());
    int to = Math.min(from + spec.size(), matching.size());
    return Result.success(new IndexSearchResult(matching.subList(from, to), matching.size()));
  }

  private static Comparator<IndexHit> order(IndexSort sort) {
    Comparator<IndexHit> tie =
        Comparator.comparing((IndexHit h) -> h.document().jobPostingId().value().toString());
    if (sort == null) {
      return Comparator.comparingDouble(IndexHit::score).reversed().thenComparing(tie);
    }
    Comparator<IndexHit> byField =
        (a, b) -> {
          Object x = SpecEvaluator.valueOf(a.document(), sort.field());
          Object y = SpecEvaluator.valueOf(b.document(), sort.field());
          if (x == null || y == null) {
            return x == null ? (y == null ? 0 : 1) : -1; // nulls last in both directions
          }
          int c = SpecEvaluator.compare(x, y);
          return sort.ascending() ? c : -c;
        };
    return byField.thenComparing(tie);
  }

  @Override
  public List<String> topSkillCodes(int limit) {
    check();
    Map<String, Long> counts = new LinkedHashMap<>();
    docs.values().forEach(d -> d.skillCodes().forEach(s -> counts.merge(s, 1L, Long::sum)));
    return counts.entrySet().stream()
        .sorted(
            Map.Entry.<String, Long>comparingByValue()
                .reversed()
                .thenComparing(Map.Entry.comparingByKey()))
        .limit(limit)
        .map(Map.Entry::getKey)
        .toList();
  }

  @Override
  public Object snapshot() {
    return new LinkedHashMap<>(docs);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    docs = new LinkedHashMap<>((Map<JobPostingId, JobListingDocument>) snapshot);
  }
}
