package org.jobsite.taxonomy.domain.policy;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/**
 * INV-BC02-14, application part: only ADMIN may propose, withdraw, import or publish; in-process
 * callers without the role get {@code TAXONOMY_FORBIDDEN} (the API also checks role and MFA).
 */
public final class CuratorPolicy {

  public Result<Void> authorize(Actor actor) {
    return actor != null && actor.hasRole(Role.ADMIN)
        ? Result.success()
        : Result.failure(TaxonomyErrors.forbidden());
  }
}
