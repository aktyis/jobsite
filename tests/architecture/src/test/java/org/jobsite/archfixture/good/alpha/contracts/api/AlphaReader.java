package org.jobsite.archfixture.good.alpha.contracts.api;

import java.util.Optional;
import java.util.UUID;
import org.jobsite.archfixture.kernel.domain.Error;
import org.jobsite.archfixture.kernel.domain.ErrorKind;
import org.jobsite.archfixture.kernel.domain.Result;

public interface AlphaReader {
  Optional<AlphaView> find(UUID alphaId);

  Result<Void> touch(UUID alphaId);

  default Error notFound() {
    return new Error("ALPHA_NOT_FOUND", "not found", ErrorKind.NOT_FOUND);
  }
}
