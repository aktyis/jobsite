package org.jobsite.partnerintegration.contracts.api;

import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Partner directory for the BC-14 admin panel (XR-30, XR-50). */
public interface PartnerDirectoryReader {

  /** One partner, or empty if unknown. */
  Optional<PartnerSummaryView> findById(PartnerId id);

  /**
   * A page of partners.
   *
   * @param statuses {@code PartnerStatus} names (REGISTERED, APPROVED, SUSPENDED); empty = all
   * @param page zero-based page number
   * @param size page size
   */
  Page<PartnerSummaryView> list(Set<String> statuses, int page, int size);
}
