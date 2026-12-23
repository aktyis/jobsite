package org.jobsite.applicationtracking.application.query;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * What the employer sees when opening an application: the frozen confirmed profile and a CV link,
 * never a name or contact (INV-BC13-14, G-XQ-33). {@code resumeUrl} is a credential: it is never
 * logged.
 */
public record EmployerApplicationDetail(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    UUID jobSeekerId,
    String status,
    Instant submittedAt,
    String profileSnapshotJson,
    URI resumeUrl,
    List<StatusChangeView> history) {

  public EmployerApplicationDetail {
    history = List.copyOf(history);
  }

  @Override
  public String toString() {
    return "EmployerApplicationDetail[applicationId=" + applicationId + ", status=" + status + "]";
  }
}
