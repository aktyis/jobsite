package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The owner's data export (US-16 AC4). */
public record ExportMyDataQuery(JobSeekerId jobSeekerId) implements Query<SeekerDataExport> {}
