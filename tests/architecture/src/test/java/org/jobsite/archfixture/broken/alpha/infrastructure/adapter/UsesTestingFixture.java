package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.jobsite.archfixture.kernel.testing.FixtureClock;

/** K02: production code never uses buildingblocks.testing. */
public final class UsesTestingFixture {
  FixtureClock clock;
}
