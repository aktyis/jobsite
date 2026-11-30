package org.jobsite.archfixture.good.alpha.domain.repository;

import java.util.Optional;
import org.jobsite.archfixture.good.alpha.domain.model.Alpha;
import org.jobsite.archfixture.good.alpha.domain.model.AlphaId;

public interface AlphaRepository {
  Optional<Alpha> findById(AlphaId id);

  void save(Alpha alpha);
}
