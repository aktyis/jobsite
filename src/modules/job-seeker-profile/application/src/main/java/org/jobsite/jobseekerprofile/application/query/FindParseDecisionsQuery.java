package org.jobsite.jobseekerprofile.application.query;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;

/** Backs SeekerProfileReader.findParseDecisions. */
public record FindParseDecisionsQuery(JobSeekerId jobSeekerId, UUID resumeId)
    implements Query<List<ParseDecisionDto>> {}
