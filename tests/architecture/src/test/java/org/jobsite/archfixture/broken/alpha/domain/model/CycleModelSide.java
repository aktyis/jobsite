package org.jobsite.archfixture.broken.alpha.domain.model;

import org.jobsite.archfixture.broken.alpha.domain.service.CycleServiceSide;

/** R13: cycle domain.model <-> domain.service (still banned, §J Q-2). */
public final class CycleModelSide {
  CycleServiceSide service;
}
