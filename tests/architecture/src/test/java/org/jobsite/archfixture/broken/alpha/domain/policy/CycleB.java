package org.jobsite.archfixture.broken.alpha.domain.policy;

import org.jobsite.archfixture.broken.alpha.domain.model.CycleA;

/** R13: cycle domain.policy <-> domain.model. */
public final class CycleB {
  CycleA a;
}
