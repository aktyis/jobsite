package org.jobsite.applicationtracking.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** The confirmed profile as ApplyToJob stores it; the body holds personal data. */
public record SeekerProfileSnapshot(
    String accountStatus, String profileJson, long profileRevision, DocumentId resumeDocumentId) {

  public SeekerProfileSnapshot {
    Objects.requireNonNull(accountStatus, "accountStatus");
    Objects.requireNonNull(profileJson, "profileJson");
  }

  /** The account status of an active seeker. */
  public static final String ACTIVE = "ACTIVE";

  public boolean isActive() {
    return ACTIVE.equals(accountStatus);
  }

  @Override
  public String toString() {
    return "SeekerProfileSnapshot[accountStatus="
        + accountStatus
        + ", revision="
        + profileRevision
        + "]";
  }
}
