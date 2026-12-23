package org.jobsite.applicationtracking.infrastructure.config;

import org.jobsite.applicationtracking.application.ApplicationTrackingApplicationModule;
import org.jobsite.buildingblocks.application.ModuleId;

/** The BC-13 module id (schema application_tracking). */
public final class ApplicationTrackingModule {

  public static final ModuleId ID = ApplicationTrackingApplicationModule.ID;

  private ApplicationTrackingModule() {}
}
