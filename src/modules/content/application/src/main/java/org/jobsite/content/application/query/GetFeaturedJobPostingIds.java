package org.jobsite.content.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** The editors' featured job selection (BC-12 homepage, INV-12). */
public record GetFeaturedJobPostingIds() implements Query<List<JobPostingId>> {}
