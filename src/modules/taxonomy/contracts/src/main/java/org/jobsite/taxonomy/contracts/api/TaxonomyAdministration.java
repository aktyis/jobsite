package org.jobsite.taxonomy.contracts.api;

import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** Administration of the taxonomy, called by BC-14 (BC-02 §9.3, TD §13.1). */
@StaffOnly
public interface TaxonomyAdministration {

  /**
   * Publishes the open change set as a new release (emits #36).
   *
   * @param actingAdmin the admin; {@code AdminId.value = UserAccountId.value} (G-XQ-12)
   */
  Result<TaxonomyVersion> publishRelease(AdminId actingAdmin);

  /** The open change set. */
  Result<ChangeSetView> currentChangeSet();
}
