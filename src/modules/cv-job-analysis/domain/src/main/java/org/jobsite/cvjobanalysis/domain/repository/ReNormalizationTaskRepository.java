package org.jobsite.cvjobanalysis.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;

/** Queue of re-normalization tasks; one pending task per (target, taxonomy version). */
public interface ReNormalizationTaskRepository {
  /** Inserts the tasks that do not exist yet; returns the number inserted. */
  int enqueue(List<ReNormalizationTask> tasks);

  List<ReNormalizationTask> fetchPending(int limit);

  Optional<ReNormalizationTask> findById(UUID id);

  /**
   * Claims a task for processing inside the caller's transaction: present only while the task is
   * still PENDING and no other node holds it (row lock, skip locked). The default answers like
   * {@link #findById}, which is right for single-node in-memory implementations.
   */
  default Optional<ReNormalizationTask> claimPending(UUID id) {
    return findById(id);
  }

  void markDone(UUID id, Instant at);

  void markFailed(UUID id, String errorCode, Instant at);

  /** Back to PENDING with attempts + 1. */
  void markRetry(UUID id, String errorCode);

  int deleteForSeeker(JobSeekerId seeker);
}
