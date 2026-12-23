package org.jobsite.taxonomy.api;

import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.springframework.http.HttpStatus;

/** Endpoint-specific statuses of BC-02 §12 that no {@code ErrorKind} expresses. */
final class TaxonomyResponses {

  /** 422 on every propose endpoint. */
  static final Set<String> PROPOSE_422 =
      Set.of(
          TaxonomyErrors.PARENT_NOT_FOUND,
          TaxonomyErrors.HIERARCHY_CYCLE,
          TaxonomyErrors.ORDER_INVALID,
          TaxonomyErrors.ATTRIBUTE_INVALID,
          TaxonomyErrors.REPLACEMENT_INVALID);

  /** 422 for the publish re-check (the same codes are 409 at propose time). */
  static final Set<String> PUBLISH_422 =
      Set.of(
          TaxonomyErrors.SYNONYM_CONFLICT,
          TaxonomyErrors.HIERARCHY_CYCLE,
          TaxonomyErrors.ATTRIBUTE_INVALID,
          TaxonomyErrors.PARENT_NOT_FOUND,
          TaxonomyErrors.ORDER_INVALID,
          TaxonomyErrors.REPLACEMENT_INVALID,
          TaxonomyErrors.CODE_ALREADY_EXISTS,
          TaxonomyErrors.ITEM_NOT_FOUND,
          TaxonomyErrors.ITEM_ALREADY_RETIRED);

  private TaxonomyResponses() {}

  /** Throws a 422 problem when the failure code is in {@code codes}; otherwise returns. */
  static <T> Result<T> unprocessable(Result<T> result, Set<String> codes) {
    if (result.isFailure() && codes.contains(result.error().code())) {
      throw new TaxonomyProblemException(HttpStatus.UNPROCESSABLE_ENTITY, result.error(), null);
    }
    return result;
  }
}
