package org.jobsite.archfixture.broken.alpha.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** N05: JPA entities are named <Name>JpaEntity. */
@Entity(name = "AlphaRecord")
@Table(schema = "alpha", name = "record")
public class AlphaRecord {
  @Id Long id;
}
