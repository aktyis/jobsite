package org.jobsite.archfixture.broken.alpha.domain.model;

import org.jobsite.archfixture.broken.alpha.application.AlphaService;

/** R04 (and R01): domain must not depend on application. */
public final class DomainUsesApplication {
  AlphaService service;
}
