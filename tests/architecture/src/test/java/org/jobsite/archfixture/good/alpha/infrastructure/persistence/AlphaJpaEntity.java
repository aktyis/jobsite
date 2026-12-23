package org.jobsite.archfixture.good.alpha.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity(name = "AlphaAlpha")
@Table(schema = "alpha", name = "alpha")
public class AlphaJpaEntity {
  @Id private UUID id;

  protected AlphaJpaEntity() {}

  public UUID id() {
    return id;
  }
}
