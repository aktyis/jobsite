package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** R19: @Entity only in infrastructure.persistence. */
@Entity(name = "AlphaOutside")
@Table(schema = "alpha", name = "outside")
public class EntityOutsidePersistence {
  @Id Long id;
}
