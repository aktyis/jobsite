package org.jobsite.archfixture.broken.alpha.api;

import org.jobsite.archfixture.broken.alpha.domain.repository.AlphaRepository;

/** R05: controllers go through the buses, not repositories. */
public final class ApiUsesRepository {
  AlphaRepository repository;
}
