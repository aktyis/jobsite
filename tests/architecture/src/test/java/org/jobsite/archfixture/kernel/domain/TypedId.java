package org.jobsite.archfixture.kernel.domain;

import java.util.UUID;

public interface TypedId extends Identifier {
  UUID value();
}
