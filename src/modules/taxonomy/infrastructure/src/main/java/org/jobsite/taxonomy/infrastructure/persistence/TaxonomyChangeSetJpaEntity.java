package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code taxonomy.taxonomy_change_set}. */
@Entity(name = "TaxonomyChangeSet")
@Table(schema = "taxonomy", name = "taxonomy_change_set")
public class TaxonomyChangeSetJpaEntity {

  @Id
  @Column(name = "change_set_id")
  UUID id;

  @Column(name = "status", nullable = false, length = 12)
  String status;

  @Column(name = "opened_at", nullable = false)
  Instant openedAt;

  @Column(name = "published_at")
  Instant publishedAt;

  @Column(name = "published_version")
  Long publishedVersion;

  @Version
  @Column(name = "version", nullable = false)
  long version;

  protected TaxonomyChangeSetJpaEntity() {}
}
