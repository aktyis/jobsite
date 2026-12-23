package org.jobsite.jobseekerprofile.acceptance.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;

/**
 * In-memory {@code retired_skill_task} (Q-BC04-PL-03): PK {@code (job_seeker_id,
 * taxonomy_version)}, {@link #addIfAbsent} = {@code INSERT … ON CONFLICT DO NOTHING}.
 */
public final class InMemoryRetiredSkillTaskRepository implements RetiredSkillTaskRepository {

  private record Key(JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion) {}

  private final Map<Key, RetiredSkillTask> tasks = new LinkedHashMap<>();

  @Override
  public synchronized void addIfAbsent(RetiredSkillTask task) {
    Objects.requireNonNull(task, "task");
    tasks.putIfAbsent(new Key(task.jobSeekerId(), task.taxonomyVersion()), task);
  }

  @Override
  public synchronized List<RetiredSkillTask> findBatch(int limit) {
    List<RetiredSkillTask> all = new ArrayList<>(tasks.values());
    return List.copyOf(all.subList(0, Math.min(limit, all.size())));
  }

  @Override
  public synchronized void delete(JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion) {
    tasks.remove(new Key(jobSeekerId, taxonomyVersion));
  }

  public synchronized int size() {
    return tasks.size();
  }
}
