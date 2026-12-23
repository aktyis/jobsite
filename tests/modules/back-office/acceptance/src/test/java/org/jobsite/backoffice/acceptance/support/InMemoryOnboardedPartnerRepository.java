package org.jobsite.backoffice.acceptance.support;

import java.util.Comparator;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.repository.OnboardedPartnerRepository;

/** In-memory {@code onboarded_partner}: primary key = partner id, insert-if-absent. */
public final class InMemoryOnboardedPartnerRepository extends MapStore<UUID, OnboardedPartnerEntry>
    implements OnboardedPartnerRepository {

  @Override
  public boolean insertIfAbsent(OnboardedPartnerEntry entry) {
    if (rows.containsKey(entry.partnerId().value())) {
      return false;
    }
    rows.put(entry.partnerId().value(), entry);
    countSave();
    return true;
  }

  @Override
  public PagedItems<OnboardedPartnerEntry> page(int page, int size) {
    return Slices.page(
        rows.values().stream()
            .sorted(Comparator.comparing(OnboardedPartnerEntry::onboardedAt).reversed())
            .toList(),
        page,
        size);
  }
}
