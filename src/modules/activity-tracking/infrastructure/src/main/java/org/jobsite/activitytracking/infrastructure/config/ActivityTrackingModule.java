package org.jobsite.activitytracking.infrastructure.config;

import org.jobsite.activitytracking.application.ActivityTrackingApplicationModule;
import org.jobsite.buildingblocks.application.ModuleId;

/** The BC-10 module id (schema {@code activity_tracking}). */
public final class ActivityTrackingModule {

  public static final ModuleId ID = ActivityTrackingApplicationModule.ID;

  private ActivityTrackingModule() {}
}
