package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

public record PartnerSource(
    PartnerId partnerId, ExternalJobRef externalJobRef, SourceAttribution attribution)
    implements PostingSource {
  public PartnerSource {
    Objects.requireNonNull(partnerId, "partnerId");
    Objects.requireNonNull(externalJobRef, "externalJobRef");
    Objects.requireNonNull(attribution, "attribution");
  }

  @Override
  public SourceType type() {
    return SourceType.PARTNER;
  }
}
