package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;

/**
 * In-memory {@link SeekerAnalysisRepository}; {@code findUsingAnyCode} uses {@code usedCodes()}.
 */
public final class InMemorySeekerAnalysisRepository
    implements SeekerAnalysisRepository, Snapshottable {

  private Map<JobSeekerId, SeekerAnalysis> rows = new LinkedHashMap<>();

  @Override
  public Optional<SeekerAnalysis> findById(JobSeekerId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public void save(SeekerAnalysis analysis) {
    rows.put(analysis.id(), analysis);
  }

  @Override
  public List<JobSeekerId> findUsingAnyCode(Set<TaxonomyCodeRef> codes) {
    return rows.values().stream()
        .filter(a -> a.usedCodes().stream().anyMatch(codes::contains))
        .map(SeekerAnalysis::id)
        .toList();
  }

  @Override
  public int delete(JobSeekerId id) {
    return rows.remove(id) == null ? 0 : 1;
  }

  public List<SeekerAnalysis> all() {
    return new ArrayList<>(rows.values());
  }

  @Override
  public Object snapshot() {
    return new LinkedHashMap<>(rows);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    rows = new LinkedHashMap<>((Map<JobSeekerId, SeekerAnalysis>) snapshot);
  }
}
