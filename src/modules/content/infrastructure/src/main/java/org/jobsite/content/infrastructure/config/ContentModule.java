package org.jobsite.content.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.content.application.ContentApplicationModule;

/** Identity of BC-06 Content (Foundations §3.1 fixed class). */
public final class ContentModule {

  public static final ModuleId ID = ContentApplicationModule.MODULE;

  private ContentModule() {}
}
