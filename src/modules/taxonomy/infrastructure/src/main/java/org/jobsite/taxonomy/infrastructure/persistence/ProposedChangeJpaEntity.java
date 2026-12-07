package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Row of {@code taxonomy.proposed_change}; {@code data} is the proposal content as JSON. */
@Entity(name = "TaxonomyProposedChange")
@Table(schema = "taxonomy", name = "proposed_change")
public class ProposedChangeJpaEntity {

  @Id
  @Column(name = "proposal_id")
  UUID id;

  @Column(name = "change_set_id", nullable = false)
  UUID changeSetId;

  @Column(name = "item_type", nullable = false, length = 20)
  String itemType;

  @Column(name = "item_code", nullable = false, length = 120)
  String itemCode;

  @Column(name = "change_type", nullable = false, length = 20)
  String changeType;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "data", nullable = false)
  String data;

  @Column(name = "proposed_by", nullable = false)
  UUID proposedBy;

  @Column(name = "proposed_at", nullable = false)
  Instant proposedAt;

  @Column(name = "seq", nullable = false)
  int seq;

  protected ProposedChangeJpaEntity() {}
}
