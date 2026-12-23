package org.jobsite.taxonomy.domain.service;

import java.time.Clock;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.ReleaseChange;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;

/** Creates releases (BC-02 §7); an empty list of changes is rejected (INV-BC02-09). */
public final class TaxonomyReleaseFactory {

  public Result<TaxonomyRelease> create(
      TaxonomyVersion version,
      List<ReleaseChange> changes,
      UserAccountId publishedBy,
      ChangeSetId changeSet,
      Clock clock) {
    if (changes == null || changes.isEmpty()) {
      return Result.failure(TaxonomyErrors.changeSetEmpty());
    }
    return Result.success(
        TaxonomyRelease.create(version, changes, publishedBy, clock.instant(), changeSet));
  }
}
