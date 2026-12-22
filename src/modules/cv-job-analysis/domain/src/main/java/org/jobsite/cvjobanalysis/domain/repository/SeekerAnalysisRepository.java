package org.jobsite.cvjobanalysis.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;

/** Store of {@link SeekerAnalysis}. */
public interface SeekerAnalysisRepository {
  Optional<SeekerAnalysis> findById(JobSeekerId id);

  void save(SeekerAnalysis analysis);

  /** Seekers whose profile uses any of the codes (code index). */
  List<JobSeekerId> findUsingAnyCode(Set<TaxonomyCodeRef> codes);

  int delete(JobSeekerId id);
}
