package org.jobsite.partnerintegration.contracts.api;

import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Partner directory for the BC-14 admin panel (XR-30, XR-50). */
@StaffOnly
public interface PartnerDirectoryReader {

  /** One partner, or empty if unknown. */
  Optional<PartnerSummaryView> findById(PartnerId id);

  /**
   * A page of partners.
   *
   * @param statuses {@code PartnerStatus} names (REGISTERED, APPROVED, SUSPENDED); empty = all
   * @param page zero-based page, at least 0
   * @param size page size, 1 to 100 (Foundations §3.6)
   * @throws IllegalArgumentException if {@code page < 0} or {@code size} is outside 1 to 100 (a
   *     caller bug: BC-14 validates paging at its own REST boundary)
   */
  Page<PartnerSummaryView> list(Set<String> statuses, int page, int size);
}
