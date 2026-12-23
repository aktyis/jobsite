package org.jobsite.archfixture.broken.alpha.api;

import org.jobsite.archfixture.broken.alpha.infrastructure.adapter.AlphaAdapter;

/** R04: api must not depend on infrastructure. */
public final class ApiUsesInfrastructure {
  AlphaAdapter adapter;
}
