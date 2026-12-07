package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Row of {@code taxonomy.training_program}. */
@Entity(name = "TaxonomyTrainingProgram")
@Table(schema = "taxonomy", name = "training_program")
public class TrainingProgramJpaEntity extends CatalogColumns {

  @Id
  @Column(name = "code", length = 64)
  String code;

  @Column(name = "provider", length = 200)
  String provider;

  protected TrainingProgramJpaEntity() {}
}
