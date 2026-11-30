package org.jobsite.archfixture.broken.alpha.domain.repository;

import org.jobsite.archfixture.broken.alpha.domain.model.ViaModel;

/** R13: part of the event -> repository -> model -> event cycle. */
public interface ViaRepository {
  ViaModel load();
}
