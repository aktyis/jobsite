package org.jobsite.employer.contracts.api;

import org.jobsite.buildingblocks.contracts.Page;

/** Employer account search for BC-14 (US-52 AC1, XR-16; package §9.3). */
public interface EmployerAdminReader {

  /**
   * Employer accounts sorted by registeredAt descending.
   *
   * @param status {@code EmployerStatus} name, or {@code null} for all
   * @param page zero-based page
   * @param size page size, 1 to 200 (otherwise {@link IllegalArgumentException}, code {@code
   *     EMPLOYER_INVALID_PAGE})
   */
  Page<EmployerAccountSummary> search(String status, int page, int size);
}
