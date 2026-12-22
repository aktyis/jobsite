package org.jobsite.jobposting.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record GetStatusHistoryQuery(Actor actor, JobPostingId id)
    implements Query<List<StatusHistoryEntryView>> {}
