package org.jobsite.backoffice.domain.port;

import java.time.Instant;
import java.util.List;
import org.jobsite.backoffice.domain.model.GroupCount;
import org.jobsite.backoffice.domain.model.PostingGrouping;
import org.jobsite.buildingblocks.domain.Result;

/** BC-07 posting counts for reports. */
public interface JobPostingStatisticsPort {

  Result<List<GroupCount>> countPublished(PostingGrouping by, Instant from, Instant to);
}
