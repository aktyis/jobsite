package org.jobsite.content.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.policy.AudienceRoleResolver;
import org.jobsite.content.domain.port.ContentReader;

/** GetDashboardNews: role from the kernel Actor (XR-03), then the INV-04 selection. */
public final class GetDashboardNewsHandler
    implements NonTransactionalQueryHandler<GetDashboardNews, DashboardNewsView> {

  private final ContentReader reader;

  public GetDashboardNewsHandler(ContentReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetDashboardNews> queryType() {
    return GetDashboardNews.class;
  }

  @Override
  public Result<DashboardNewsView> handle(GetDashboardNews q) {
    Optional<AudienceRole> role = AudienceRoleResolver.fromActor(q.actor());
    if (role.isEmpty()) {
      return Result.failure(ContentErrors.forbidden());
    }
    return AudienceNews.select(
        reader, role.get(), q.sectorCode(), q.governorateCode(), q.lang(), q.limit());
  }
}
