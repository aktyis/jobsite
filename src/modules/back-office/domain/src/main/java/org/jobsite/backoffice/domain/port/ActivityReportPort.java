package org.jobsite.backoffice.domain.port;

import java.time.Instant;
import java.util.List;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.backoffice.domain.model.TopSearchRow;
import org.jobsite.buildingblocks.domain.Result;

/** BC-10 activity counts and purge runs for reports. */
public interface ActivityReportPort {

  Result<Long> countByType(String activityType, Instant from, Instant to);

  Result<List<TopSearchRow>> topSearches(Instant from, Instant to, int limit);

  Result<List<PurgeRunRow>> recentPurgeRuns(int limit);
}
