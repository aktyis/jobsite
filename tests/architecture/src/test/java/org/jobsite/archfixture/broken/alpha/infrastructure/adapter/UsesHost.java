package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.jobsite.archfixture.broken.host.HostThing;

/** R11: nothing outside host depends on host. */
public final class UsesHost {
  HostThing thing;
}
