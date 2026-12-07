package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import org.hibernate.annotations.Immutable;

/** Row of {@code taxonomy.taxonomy_release_change} (insert only). */
@Entity(name = "TaxonomyReleaseChange")
@Table(schema = "taxonomy", name = "taxonomy_release_change")
@IdClass(TaxonomyReleaseChangeJpaEntity.Key.class)
@Immutable
public class TaxonomyReleaseChangeJpaEntity {

  @Id
  @Column(name = "version")
  Long version;

  @Id
  @Column(name = "seq")
  Integer seq;

  @Column(name = "item_type", nullable = false, length = 20)
  String itemType;

  @Column(name = "item_code", nullable = false, length = 120)
  String itemCode;

  @Column(name = "change_type", nullable = false, length = 20)
  String changeType;

  protected TaxonomyReleaseChangeJpaEntity() {}

  /** Composite key (version, seq). */
  public static class Key implements Serializable {
    private static final long serialVersionUID = 1L;
    Long version;
    Integer seq;

    public Key() {}

    @Override
    public boolean equals(Object o) {
      return o instanceof Key k && Objects.equals(version, k.version) && Objects.equals(seq, k.seq);
    }

    @Override
    public int hashCode() {
      return Objects.hash(version, seq);
    }
  }
}
