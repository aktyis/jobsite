package org.jobsite.archfixture.broken.alpha.domain.model;

import org.jobsite.archfixture.kernel.domain.ValueObject;

/** R14: a value object must be a record or enum. */
public final class MutableValue implements ValueObject {
  String value;
}
