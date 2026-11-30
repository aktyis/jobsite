package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.jobsite.archfixture.broken.alpha.api.AlphaApiHelper;

/** R04: infrastructure must not depend on api. */
public final class InfrastructureUsesApi {
  AlphaApiHelper helper;
}
