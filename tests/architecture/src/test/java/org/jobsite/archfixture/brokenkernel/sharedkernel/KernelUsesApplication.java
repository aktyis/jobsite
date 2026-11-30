package org.jobsite.archfixture.brokenkernel.sharedkernel;

import org.jobsite.archfixture.brokenkernel.application.AppType;

/** K01: sharedkernel must not depend on buildingblocks.application. */
public final class KernelUsesApplication {
  AppType app;
}
