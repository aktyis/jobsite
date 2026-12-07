package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Row of {@code taxonomy.taxonomy_release} (insert only; a trigger rejects updates). */
@Entity(name = "TaxonomyRelease")
@Table(schema = "taxonomy", name = "taxonomy_release")
@Immutable
public class TaxonomyReleaseJpaEntity {

  @Id
  @Column(name = "version")
  Long version;

  @Column(name = "change_set_id")
  UUID changeSetId;

  @Column(name = "published_by", nullable = false)
  UUID publishedBy;

  @Column(name = "published_at", nullable = false)
  Instant publishedAt;

  protected TaxonomyReleaseJpaEntity() {}
}
