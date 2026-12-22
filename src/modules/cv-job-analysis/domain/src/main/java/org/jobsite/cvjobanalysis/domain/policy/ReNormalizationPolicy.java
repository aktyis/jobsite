package org.jobsite.cvjobanalysis.domain.policy;

import java.util.Set;
import org.jobsite.cvjobanalysis.domain.model.ChangeType;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChange;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChangeSet;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;

/** Decides which profiles a taxonomy release forces to be rebuilt (TD section 4.4). */
public final class ReNormalizationPolicy {

  /** True iff a used code appears in the changes as RENAMED, RETIRED or SYNONYM_CHANGED. */
  public boolean requiresRebuild(Set<TaxonomyCodeRef> usedCodes, TaxonomyChangeSet changes) {
    for (TaxonomyChange c : changes.changes()) {
      if (c.changeType() != ChangeType.ADDED
          && usedCodes.contains(new TaxonomyCodeRef(c.itemType(), c.code()))) {
        return true;
      }
    }
    return false;
  }

  /** The codes of the change set that can affect a profile (everything but ADDED). */
  public Set<TaxonomyCodeRef> affectedCodes(TaxonomyChangeSet changes) {
    return changes.changes().stream()
        .filter(c -> c.changeType() != ChangeType.ADDED)
        .map(c -> new TaxonomyCodeRef(c.itemType(), c.code()))
        .collect(java.util.stream.Collectors.toUnmodifiableSet());
  }
}
