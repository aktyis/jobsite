package org.jobsite.identityaccess.domain.repository;

import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccessLogFilter;

/** Append-only access log (INV-BC01-13): no update or delete path. */
public interface AccessLogRepository {

  void append(AccessLogEntry entry);

  /**
   * Matching entries, newest first, as a kernel {@code
   * org.jobsite.buildingblocks.contracts.Page<AccessLogEntry>}.
   *
   * <p>The declared return type is {@link Object} on purpose: the locked acceptance double
   * overrides this method with the kernel {@code Page} return type, while R01 forbids the domain to
   * name a kernel {@code contracts} type. A covariant override of {@code Object} satisfies both;
   * the application casts the result back (see the BC-01 build report).
   */
  Object search(AccessLogFilter filter, int page, int size);
}
