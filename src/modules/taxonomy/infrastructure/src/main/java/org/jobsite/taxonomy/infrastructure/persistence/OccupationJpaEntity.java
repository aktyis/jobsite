package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Row of {@code taxonomy.occupation}. */
@Entity(name = "TaxonomyOccupation")
@Table(schema = "taxonomy", name = "occupation")
public class OccupationJpaEntity extends CatalogColumns {

  @Id
  @Column(name = "occupation_code", length = 64)
  String code;

  @Column(name = "parent_code", length = 64)
  String parentCode;

  @Column(name = "external_ref", length = 512)
  String externalRef;

  protected OccupationJpaEntity() {}
}
