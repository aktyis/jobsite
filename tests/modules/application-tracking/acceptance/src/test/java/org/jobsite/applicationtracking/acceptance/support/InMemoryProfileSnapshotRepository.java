package org.jobsite.applicationtracking.acceptance.support;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotBody;
import org.jobsite.applicationtracking.domain.repository.ProfileSnapshotRepository;

/** In-memory snapshot bodies, one per application (insert-only, INV-BC13-04). */
public final class InMemoryProfileSnapshotRepository
    extends MapStore<ApplicationId, ProfileSnapshotBody> implements ProfileSnapshotRepository {

  @Override
  public void insert(
      UUID snapshotId,
      ApplicationId applicationId,
      String profileJson,
      long profileRevision,
      Instant capturedAt) {
    if (rows.containsKey(applicationId)) {
      throw new IllegalStateException("snapshot already stored for " + applicationId);
    }
    rows.put(
        applicationId,
        new ProfileSnapshotBody(
            snapshotId, applicationId, profileJson, profileRevision, capturedAt));
    countSave();
  }

  @Override
  public Optional<ProfileSnapshotBody> findByApplication(ApplicationId applicationId) {
    return Optional.ofNullable(rows.get(applicationId));
  }

  @Override
  public int deleteByApplications(Collection<ApplicationId> applicationIds) {
    int before = rows.size();
    applicationIds.forEach(rows::remove);
    return before - rows.size();
  }

  public int size() {
    return rows.size();
  }

  public boolean has(ApplicationId applicationId) {
    return rows.containsKey(applicationId);
  }
}
