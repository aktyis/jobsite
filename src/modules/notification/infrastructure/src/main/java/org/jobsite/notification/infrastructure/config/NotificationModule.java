package org.jobsite.notification.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.notification.application.NotificationApplicationModule;

/** The BC-15 module id (schema notification). */
public final class NotificationModule {

  public static final ModuleId ID = NotificationApplicationModule.ID;

  private NotificationModule() {}
}
