package org.jobsite.archfixture.broken.alpha.contracts.api;

import org.jobsite.archfixture.kernel.domain.Entity;

/** R03: Entity is not on the contracts allow-list. */
public interface ContractsUseKernelEntity {
  Entity<?> load(String id);
}
