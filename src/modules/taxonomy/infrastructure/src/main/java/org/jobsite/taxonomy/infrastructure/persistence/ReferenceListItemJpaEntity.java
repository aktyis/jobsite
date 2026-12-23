package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Row of {@code taxonomy.reference_list_item}. */
@Entity(name = "TaxonomyReferenceListItem")
@Table(schema = "taxonomy", name = "reference_list_item")
@IdClass(ReferenceListItemJpaEntity.Key.class)
public class ReferenceListItemJpaEntity {

  @Id
  @Column(name = "list_key", length = 48)
  String listKey;

  @Id
  @Column(name = "code", length = 64)
  String code;

  @Column(name = "label_ar", nullable = false, length = 200)
  String labelAr;

  @Column(name = "label_en", nullable = false, length = 200)
  String labelEn;

  @Column(name = "sort_order", nullable = false)
  int sortOrder;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "attributes", nullable = false)
  String attributes;

  @Column(name = "status", nullable = false, length = 8)
  String status;

  @Column(name = "introduced_in_version", nullable = false)
  long introducedInVersion;

  @Column(name = "retired_in_version")
  Long retiredInVersion;

  protected ReferenceListItemJpaEntity() {}

  /** Composite key (list_key, code). */
  public static class Key implements Serializable {
    private static final long serialVersionUID = 1L;
    String listKey;
    String code;

    public Key() {}

    Key(String listKey, String code) {
      this.listKey = listKey;
      this.code = code;
    }

    @Override
    public boolean equals(Object o) {
      return o instanceof Key k
          && Objects.equals(listKey, k.listKey)
          && Objects.equals(code, k.code);
    }

    @Override
    public int hashCode() {
      return Objects.hash(listKey, code);
    }
  }
}
