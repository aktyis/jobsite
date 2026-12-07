package org.jobsite.taxonomy.application.command;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;

/** {@link TermView} list → validated synonyms ({@code TAXONOMY_LABEL_REQUIRED} on a bad term). */
final class Terms {

  private Terms() {}

  static Result<List<LocalizedTerm>> of(List<TermView> views) {
    List<LocalizedTerm> terms = new ArrayList<>();
    if (views != null) {
      for (TermView v : views) {
        Result<LocalizedTerm> t =
            v == null ? LocalizedTerm.of(null, null) : LocalizedTerm.of(v.language(), v.term());
        if (t.isFailure()) {
          return Result.failure(t.error());
        }
        terms.add(t.value());
      }
    }
    return Result.success(terms);
  }
}
