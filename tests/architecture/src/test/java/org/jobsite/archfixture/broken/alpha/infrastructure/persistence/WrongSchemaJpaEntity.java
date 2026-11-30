package org.jobsite.archfixture.broken.alpha.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** R19: alpha maps a table in schema beta. */
@Entity(name = "AlphaWrongSchema")
@Table(schema = "beta", name = "thing")
public class WrongSchemaJpaEntity {
  @Id Long id;
}
