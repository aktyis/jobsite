package org.jobsite.archfixture.broken.alpha.domain.model;

import org.jobsite.archfixture.broken.alpha.domain.policy.CycleB;

/** R13: cycle domain.model <-> domain.policy. */
public final class CycleA {
  CycleB b;
}
