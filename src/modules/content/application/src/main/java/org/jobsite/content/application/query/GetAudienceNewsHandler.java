package org.jobsite.content.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.port.ContentReader;

/** GetAudienceNews: the INV-04 selection for a given role. */
public final class GetAudienceNewsHandler
    implements NonTransactionalQueryHandler<GetAudienceNews, DashboardNewsView> {

  private final ContentReader reader;

  public GetAudienceNewsHandler(ContentReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetAudienceNews> queryType() {
    return GetAudienceNews.class;
  }

  @Override
  public Result<DashboardNewsView> handle(GetAudienceNews q) {
    if (q.role() == null) {
      return Result.failure(ContentErrors.invalidQuery("role is required"));
    }
    return AudienceNews.select(
        reader,
        ContentViews.domain(q.role()),
        q.sectorCode(),
        q.governorateCode(),
        q.lang(),
        q.limit());
  }
}
