package org.jobsite.jobdiscovery.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.jobdiscovery.application.JobDiscoveryApplicationModule;

/** The BC-12 module id (schema job_discovery). */
public final class JobDiscoveryModule {

  public static final ModuleId ID = JobDiscoveryApplicationModule.ID;

  private JobDiscoveryModule() {}
}
