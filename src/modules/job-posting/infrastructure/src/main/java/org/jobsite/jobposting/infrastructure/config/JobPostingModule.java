package org.jobsite.jobposting.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.jobposting.application.JobPostingApplicationModule;

/** The BC-07 module id (schema {@code job_posting}). */
public final class JobPostingModule {

  public static final ModuleId ID = JobPostingApplicationModule.ID;

  private JobPostingModule() {}
}
