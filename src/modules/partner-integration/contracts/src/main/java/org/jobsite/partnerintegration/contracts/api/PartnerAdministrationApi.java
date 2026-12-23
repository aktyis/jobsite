package org.jobsite.partnerintegration.contracts.api;

import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/**
 * Partner administration commands, used by BC-14 Back-Office only (admin commands go through BO, TD
 * §2 rule 8). Each runs through {@code CommandBus.send} (K-47).
 */
@StaffOnly
public interface PartnerAdministrationApi {

  /**
   * Approves a MoL-recommended partner; publishes #34.
   *
   * @return failures PARTNER_INTEGRATION_NOT_FOUND, PARTNER_INTEGRATION_NOT_MOL_RECOMMENDED,
   *     PARTNER_INTEGRATION_INVALID_TRANSITION
   */
  Result<Void> approve(PartnerId id, AdminId adminId);

  /**
   * Sets or clears the MoL-recommended flag (FR-97).
   *
   * @return failure PARTNER_INTEGRATION_NOT_FOUND
   */
  Result<Void> setMoLRecommended(PartnerId id, AdminId adminId, boolean recommended);

  /**
   * Suspends an approved partner; new imports are refused (G-XQ-40).
   *
   * @return failures PARTNER_INTEGRATION_NOT_FOUND, PARTNER_INTEGRATION_REASON_REQUIRED,
   *     PARTNER_INTEGRATION_INVALID_TRANSITION
   */
  Result<Void> suspend(PartnerId id, AdminId adminId, String reason);

  /**
   * Reinstates a suspended partner.
   *
   * @return failures PARTNER_INTEGRATION_NOT_FOUND, PARTNER_INTEGRATION_INVALID_TRANSITION
   */
  Result<Void> reinstate(PartnerId id, AdminId adminId);
}
