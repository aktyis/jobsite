package org.jobsite.identityaccess.domain.repository;

import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;

/** Append-only access log (INV-BC01-13): no update or delete path. */
public interface AccessLogRepository {

  void append(AccessLogEntry entry);

  /** Matching entries, newest first. */
  Page<AccessLogEntry> search(AccessLogFilter filter, int page, int size);
}
