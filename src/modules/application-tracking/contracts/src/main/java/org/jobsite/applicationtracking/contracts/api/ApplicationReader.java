package org.jobsite.applicationtracking.contracts.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Public read API of BC-13 (package §9.3), for BC-15 Notification (recipient fallback) and other
 * read-only consumers. No personal data.
 */
public interface ApplicationReader {

  /** The application, or empty if it does not exist. */
  Optional<ApplicationSummaryView> findById(UUID applicationId);
}
