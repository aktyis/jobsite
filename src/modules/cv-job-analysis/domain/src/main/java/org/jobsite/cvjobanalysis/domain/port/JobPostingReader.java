package org.jobsite.cvjobanalysis.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Port to BC-07: the posting data needed for the analysis. */
public interface JobPostingReader {
  Result<Optional<PostingData>> findById(JobPostingId id);
}
