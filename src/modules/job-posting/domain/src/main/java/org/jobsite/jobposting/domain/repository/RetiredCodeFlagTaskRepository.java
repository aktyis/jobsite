package org.jobsite.jobposting.domain.repository;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;

/** Task rows of #36 flagging (Q-BC07-P05); key is (posting, taxonomy version). */
public interface RetiredCodeFlagTaskRepository {
  void addIfAbsent(RetiredCodeFlagTask task);

  List<RetiredCodeFlagTask> findBatch(int limit);

  void delete(JobPostingId jobPostingId, TaxonomyVersion taxonomyVersion);
}
