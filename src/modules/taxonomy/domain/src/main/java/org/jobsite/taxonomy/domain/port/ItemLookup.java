package org.jobsite.taxonomy.domain.port;

import java.util.Optional;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;

/** Status of an item by type and code (INV-BC02-04, {@code ReplacementSpecification}). */
public interface ItemLookup {

  /** The status, or empty if no such item ({@code "<listKey>:<code>"} for reference items). */
  Optional<TaxonomyItemStatus> statusOf(TaxonomyItemType type, String code);
}
