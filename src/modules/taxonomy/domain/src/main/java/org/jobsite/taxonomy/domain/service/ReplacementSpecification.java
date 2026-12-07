package org.jobsite.taxonomy.domain.service;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.port.ItemLookup;

/**
 * INV-BC02-04 (BC-02 §7): a replacement, if given, is another item of the same type that is ACTIVE
 * (after the release, as {@code lookup} sees it); otherwise {@code TAXONOMY_REPLACEMENT_INVALID}.
 */
public final class ReplacementSpecification {

  public Result<Void> isSatisfiedBy(
      TaxonomyItemType type, String code, String replacedBy, ItemLookup lookup) {
    if (replacedBy == null) {
      return Result.success();
    }
    if (replacedBy.equals(code)) {
      return Result.failure(TaxonomyErrors.replacementInvalid());
    }
    boolean active =
        lookup.statusOf(type, replacedBy).map(s -> s == TaxonomyItemStatus.ACTIVE).orElse(false);
    return active ? Result.success() : Result.failure(TaxonomyErrors.replacementInvalid());
  }
}
