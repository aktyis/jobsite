package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

/** Columns shared by the catalog item tables (BC-02 §11 skill, occupation, training_program). */
@MappedSuperclass
abstract class CatalogColumns {

  @Column(name = "label_ar", nullable = false, length = 200)
  String labelAr;

  @Column(name = "label_en", nullable = false, length = 200)
  String labelEn;

  @Column(name = "label_ar_norm", nullable = false, length = 200)
  String labelArNorm;

  @Column(name = "label_en_norm", nullable = false, length = 200)
  String labelEnNorm;

  @Column(name = "status", nullable = false, length = 8)
  String status;

  @Column(name = "replaced_by", length = 64)
  String replacedBy;

  @Column(name = "introduced_in_version", nullable = false)
  long introducedInVersion;

  @Column(name = "last_changed_in_version", nullable = false)
  long lastChangedInVersion;

  @Column(name = "retired_in_version")
  Long retiredInVersion;

  @Version
  @Column(name = "version", nullable = false)
  long version;
}
