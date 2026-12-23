package org.jobsite.taxonomy.domain.service;

import java.util.HashSet;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.port.OccupationGraph;

/**
 * INV-BC02-06 (BC-02 §7): the parent must exist (published or in the same change set) and must not
 * create a cycle; an occupation that is its own parent is a cycle.
 */
public final class OccupationHierarchySpecification {

  public Result<Void> isSatisfiedBy(
      OccupationCode code, OccupationCode parent, OccupationGraph graph) {
    if (parent == null) {
      return Result.success();
    }
    if (parent.equals(code)) {
      return Result.failure(TaxonomyErrors.hierarchyCycle());
    }
    if (!graph.exists(parent)) {
      return Result.failure(TaxonomyErrors.parentNotFound());
    }
    Set<OccupationCode> visited = new HashSet<>();
    OccupationCode current = parent;
    while (current != null) {
      if (current.equals(code) || !visited.add(current)) {
        return Result.failure(TaxonomyErrors.hierarchyCycle());
      }
      current = graph.parentOf(current).orElse(null);
    }
    return Result.success();
  }
}
