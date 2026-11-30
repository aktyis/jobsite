package org.jobsite.archfixture.broken.alpha.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** N05: @Entity name must be "<Pkg><Aggregate>" (default name collides across modules). */
@Entity
@Table(schema = "alpha", name = "thing")
public class ThingJpaEntity {
  @Id Long id;
}
