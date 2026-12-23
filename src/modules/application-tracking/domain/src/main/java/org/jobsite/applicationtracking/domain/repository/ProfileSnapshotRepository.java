package org.jobsite.applicationtracking.domain.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotBody;

/** The snapshot bodies: insert-only, deleted on purge (INV-BC13-04, 11). */
public interface ProfileSnapshotRepository {

  void insert(
      UUID snapshotId,
      ApplicationId applicationId,
      String profileJson,
      long profileRevision,
      Instant capturedAt);

  Optional<ProfileSnapshotBody> findByApplication(ApplicationId applicationId);

  /** Returns the number of bodies deleted. */
  int deleteByApplications(Collection<ApplicationId> applicationIds);
}
