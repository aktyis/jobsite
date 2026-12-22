package org.jobsite.partnerintegration.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.partnerintegration.application.PartnerIntegrationApplicationModule;

/** The BC-08 module id (schema {@code partner_integration}). */
public final class PartnerIntegrationModule {

  public static final ModuleId ID = PartnerIntegrationApplicationModule.ID;

  private PartnerIntegrationModule() {}
}
