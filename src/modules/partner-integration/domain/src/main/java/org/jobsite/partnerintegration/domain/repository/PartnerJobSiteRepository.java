package org.jobsite.partnerintegration.domain.repository;

import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.PartnerPage;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;

/** Persistence of the {@link PartnerJobSite} aggregate. */
public interface PartnerJobSiteRepository {

  Optional<PartnerJobSite> findById(PartnerId id);

  Optional<PartnerJobSite> findByContactUserAccountId(UserAccountId userAccountId);

  boolean existsByWebsiteKey(String uniquenessKey);

  /** Stores a new partner; a unique-key race becomes DUPLICATE_WEBSITE or USER_ALREADY_PARTNER. */
  Result<Void> add(PartnerJobSite partner);

  /** Stores a changed partner with an optimistic version check. */
  Result<Void> save(PartnerJobSite partner);

  /** Partners with one of {@code statuses} (empty = all), newest registration first. */
  PartnerPage list(Set<PartnerStatus> statuses, int page, int size);
}
