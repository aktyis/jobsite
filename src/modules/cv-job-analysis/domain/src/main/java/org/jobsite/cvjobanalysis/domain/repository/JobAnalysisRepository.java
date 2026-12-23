package org.jobsite.cvjobanalysis.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.cvjobanalysis.domain.model.JobAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;

/** Store of {@link JobAnalysis}. */
public interface JobAnalysisRepository {
  Optional<JobAnalysis> findById(JobPostingId id);

  void save(JobAnalysis analysis);

  /** Postings whose profile uses any of the codes (code index). */
  List<JobPostingId> findUsingAnyCode(Set<TaxonomyCodeRef> codes);
}
