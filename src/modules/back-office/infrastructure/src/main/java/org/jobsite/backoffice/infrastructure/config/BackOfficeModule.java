package org.jobsite.backoffice.infrastructure.config;

import org.jobsite.backoffice.application.BackOfficeApplicationModule;
import org.jobsite.buildingblocks.application.ModuleId;

/** The BC-14 module id (schema back_office). */
public final class BackOfficeModule {

  public static final ModuleId ID = BackOfficeApplicationModule.ID;

  private BackOfficeModule() {}
}
