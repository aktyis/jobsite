package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Row of {@code taxonomy.reference_list} (optimistic lock of the list aggregate). */
@Entity(name = "TaxonomyReferenceList")
@Table(schema = "taxonomy", name = "reference_list")
public class ReferenceListJpaEntity {

  @Id
  @Column(name = "list_key", length = 48)
  String listKey;

  @Column(name = "ordered", nullable = false)
  boolean ordered;

  @Version
  @Column(name = "version", nullable = false)
  long version;

  protected ReferenceListJpaEntity() {}
}
