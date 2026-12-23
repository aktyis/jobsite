package org.jobsite.archfixture.broken.alpha.domain.model;

import java.util.UUID;
import org.jobsite.archfixture.kernel.domain.TypedId;

/** R15: a typed ID has exactly one component UUID value. */
public record TwoComponentId(UUID id, String extra) implements TypedId {
  @Override
  public UUID value() {
    return id;
  }
}
