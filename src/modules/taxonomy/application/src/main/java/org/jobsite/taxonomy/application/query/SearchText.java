package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/** Q-BC02-T02: search text required, 1..100 characters after trim; a language is required. */
final class SearchText {

  static final int MAX_LENGTH = 100;

  private SearchText() {}

  static Result<String> check(String q, Language language) {
    if (q == null || language == null) {
      return Result.failure(TaxonomyErrors.invalidQuery());
    }
    String t = q.strip();
    if (t.isEmpty() || t.length() > MAX_LENGTH) {
      return Result.failure(TaxonomyErrors.invalidQuery());
    }
    return Result.success(t);
  }
}
