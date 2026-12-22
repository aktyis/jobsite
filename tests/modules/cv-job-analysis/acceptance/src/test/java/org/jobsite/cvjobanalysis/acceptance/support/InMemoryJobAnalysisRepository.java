package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.cvjobanalysis.domain.model.JobAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;

/** In-memory {@link JobAnalysisRepository}; {@code findUsingAnyCode} uses {@code usedCodes()}. */
public final class InMemoryJobAnalysisRepository implements JobAnalysisRepository, Snapshottable {

  private Map<JobPostingId, JobAnalysis> rows = new LinkedHashMap<>();

  @Override
  public Optional<JobAnalysis> findById(JobPostingId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public void save(JobAnalysis analysis) {
    rows.put(analysis.id(), analysis);
  }

  @Override
  public List<JobPostingId> findUsingAnyCode(Set<TaxonomyCodeRef> codes) {
    return rows.values().stream()
        .filter(a -> a.usedCodes().stream().anyMatch(codes::contains))
        .map(JobAnalysis::id)
        .toList();
  }

  public List<JobAnalysis> all() {
    return new ArrayList<>(rows.values());
  }

  @Override
  public Object snapshot() {
    return new LinkedHashMap<>(rows);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    rows = new LinkedHashMap<>((Map<JobPostingId, JobAnalysis>) snapshot);
  }
}
