package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;

/** Port to BC-04: confirmed profile data and stored parse decisions. */
public interface SeekerProfileReader {
  Result<Optional<ConfirmedSeekerData>> findConfirmedProfile(JobSeekerId id);

  Result<List<ParseDecision>> findParseDecisions(JobSeekerId id, ResumeId resumeId);
}
