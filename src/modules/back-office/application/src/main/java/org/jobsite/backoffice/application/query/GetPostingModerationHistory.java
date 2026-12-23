package org.jobsite.backoffice.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Status history and cases of a posting. */
public record GetPostingModerationHistory(JobPostingId jobPostingId, Actor actor)
    implements Query<PostingModerationView> {}
