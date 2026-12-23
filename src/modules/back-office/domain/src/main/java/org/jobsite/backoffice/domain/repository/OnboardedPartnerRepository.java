package org.jobsite.backoffice.domain.repository;

import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.backoffice.domain.model.PagedItems;

/** Partners that registered (from #8). */
public interface OnboardedPartnerRepository {

  boolean insertIfAbsent(OnboardedPartnerEntry entry);

  /** Newest first. */
  PagedItems<OnboardedPartnerEntry> page(int page, int size);
}
