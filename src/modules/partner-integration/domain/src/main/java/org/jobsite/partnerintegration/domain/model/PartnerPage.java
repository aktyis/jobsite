package org.jobsite.partnerintegration.domain.model;

import java.util.List;

/** A page of partners (domain type, not the kernel {@code Page}). */
public record PartnerPage(List<PartnerJobSite> items, long totalItems) {
  public PartnerPage {
    items = List.copyOf(items);
  }
}
