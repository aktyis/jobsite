package org.jobsite.identityaccess.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.identityaccess.application.IdentityAccessApplicationModule;

/** Identity of BC-01 Identity &amp; Access (Foundations §3.1 fixed class). */
public final class IdentityAccessModule {

  public static final ModuleId ID = IdentityAccessApplicationModule.MODULE;

  private IdentityAccessModule() {}
}
