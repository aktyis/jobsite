package org.jobsite.identityaccess.domain.repository;

import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccessLogFilter;
import org.jobsite.identityaccess.domain.model.AccessLogPage;

/** Append-only access log (INV-BC01-13): no update or delete path. */
public interface AccessLogRepository {

  void append(AccessLogEntry entry);

  /** Matching entries, newest first. */
  AccessLogPage search(AccessLogFilter filter, int page, int size);
}
