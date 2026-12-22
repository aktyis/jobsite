package org.jobsite.partnerintegration.application;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.application.query.FindPartnerSummaryQuery;
import org.jobsite.partnerintegration.application.query.ListPartnersQuery;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;

/** The published directory over the query bus; arguments are validated here (caller bugs throw). */
final class PartnerDirectoryReaderFacade implements PartnerDirectoryReader {

  private final QueryBus bus;

  PartnerDirectoryReaderFacade(QueryBus bus) {
    this.bus = Objects.requireNonNull(bus, "bus");
  }

  @Override
  public Optional<PartnerSummaryView> findById(PartnerId id) {
    return bus.ask(new FindPartnerSummaryQuery(id)).value();
  }

  @Override
  public Page<PartnerSummaryView> list(Set<String> statuses, int page, int size) {
    if (page < 0) {
      throw new IllegalArgumentException("page must be >= 0, was " + page);
    }
    if (size < 1 || size > 100) {
      throw new IllegalArgumentException("size must be 1 to 100, was " + size);
    }
    Set<PartnerStatus> parsed = EnumSet.noneOf(PartnerStatus.class);
    for (String s : statuses) {
      parsed.add(PartnerStatus.valueOf(s));
    }
    return bus.ask(new ListPartnersQuery(parsed, page, size)).value();
  }
}
