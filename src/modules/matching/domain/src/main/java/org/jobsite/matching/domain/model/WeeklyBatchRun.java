package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Progress of the weekly recommendation batch of one ISO week (resumable). */
public record WeeklyBatchRun(
    LocalDate batchWeek, Instant startedAt, JobSeekerId lastSeekerId, Instant completedAt) {}
