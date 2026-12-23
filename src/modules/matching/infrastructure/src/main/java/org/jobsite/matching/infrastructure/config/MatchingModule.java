package org.jobsite.matching.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.matching.application.MatchingApplicationModule;

/** The BC-11 module id (schema matching). */
public final class MatchingModule {

  public static final ModuleId ID = MatchingApplicationModule.ID;

  private MatchingModule() {}
}
