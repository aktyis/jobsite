package org.jobsite.employer.contracts.api;

import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.contracts.StaffOnly;

/** Employer account search for BC-14 (US-52 AC1, XR-16; package §9.3). */
@StaffOnly
public interface EmployerAdminReader {

  /**
   * Employer accounts sorted by registeredAt descending.
   *
   * @param status {@code EmployerStatus} name, or {@code null} for all
   * @param page zero-based page, at least 0
   * @param size page size, 1 to 100 (Foundations §3.6)
   * @throws IllegalArgumentException if {@code page < 0} or {@code size} is outside 1 to 100 (a
   *     caller bug: BC-14 validates paging at its own REST boundary)
   */
  Page<EmployerAccountSummary> search(String status, int page, int size);
}
