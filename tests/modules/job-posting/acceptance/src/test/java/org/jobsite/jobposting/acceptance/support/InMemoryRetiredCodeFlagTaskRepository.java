package org.jobsite.jobposting.acceptance.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;

/**
 * In-memory {@code retired_code_flag_task} (Q-BC07-P05): PK {@code (job_posting_id,
 * taxonomy_version)}, {@link #addIfAbsent} = {@code INSERT … ON CONFLICT DO NOTHING}.
 */
public final class InMemoryRetiredCodeFlagTaskRepository implements RetiredCodeFlagTaskRepository {

  private record Key(JobPostingId jobPostingId, TaxonomyVersion taxonomyVersion) {}

  private final Map<Key, RetiredCodeFlagTask> tasks = new LinkedHashMap<>();

  @Override
  public synchronized void addIfAbsent(RetiredCodeFlagTask task) {
    Objects.requireNonNull(task, "task");
    tasks.putIfAbsent(new Key(task.jobPostingId(), task.taxonomyVersion()), task);
  }

  @Override
  public synchronized List<RetiredCodeFlagTask> findBatch(int limit) {
    List<RetiredCodeFlagTask> all = new ArrayList<>(tasks.values());
    return List.copyOf(all.subList(0, Math.min(limit, all.size())));
  }

  @Override
  public synchronized void delete(JobPostingId jobPostingId, TaxonomyVersion taxonomyVersion) {
    tasks.remove(new Key(jobPostingId, taxonomyVersion));
  }

  public synchronized int size() {
    return tasks.size();
  }

  public synchronized List<RetiredCodeFlagTask> all() {
    return List.copyOf(tasks.values());
  }
}
