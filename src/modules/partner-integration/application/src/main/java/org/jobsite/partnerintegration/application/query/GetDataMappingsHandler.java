package org.jobsite.partnerintegration.application.query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** Lists the mapping versions with their unmapped required fields. */
public final class GetDataMappingsHandler
    implements QueryHandler<GetDataMappingsQuery, List<DataMappingVersionView>> {

  private final PartnerJobSiteRepository partners;
  private final JobSchemaCompliancePort schema;

  public GetDataMappingsHandler(PartnerJobSiteRepository partners, JobSchemaCompliancePort schema) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.schema = Objects.requireNonNull(schema, "schema");
  }

  @Override
  public Class<GetDataMappingsQuery> queryType() {
    return GetDataMappingsQuery.class;
  }

  @Override
  public Result<List<DataMappingVersionView>> handle(GetDataMappingsQuery q) {
    Result<PartnerJobSite> loaded = PartnerQueryAccess.loadFor(partners, q.partnerId(), q.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    PartnerJobSite p = loaded.value();
    var standard = schema.standardSchema();
    return Result.success(
        p.mappings().stream()
            .sorted(Comparator.comparingInt(DataMappingVersion::version).reversed())
            .map(v ->
                new DataMappingVersionView(
                    v.version(),
                    v.state().name(),
                    v.fieldMappings(),
                    p.unmappedRequiredFields(v.version(), standard),
                    v.savedAt(),
                    v.activatedAt(),
                    v.retiredAt()))
            .toList());
  }
}
