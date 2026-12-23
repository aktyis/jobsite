package org.jobsite.jobseekerprofile.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.jobseekerprofile.application.JobSeekerProfileApplicationModule;

/** Identity of BC-04 Job Seeker Profile (Foundations §3.1 fixed class). */
public final class JobSeekerProfileModule {

  public static final ModuleId ID = JobSeekerProfileApplicationModule.MODULE;

  private JobSeekerProfileModule() {}
}
