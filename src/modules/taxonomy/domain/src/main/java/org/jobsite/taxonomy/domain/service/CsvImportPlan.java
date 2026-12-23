package org.jobsite.taxonomy.domain.service;

import java.util.List;
import org.jobsite.taxonomy.domain.model.Proposal;

/**
 * Outcome of {@link CsvImportPlanner#plan}: the proposals of a valid file, or every row error
 * (INV-BC02-12: all-or-nothing).
 *
 * @param proposals the proposals, in file order (meaningful only without errors)
 * @param errors the row errors
 */
public record CsvImportPlan(List<Proposal> proposals, List<CsvRowError> errors) {

  public CsvImportPlan {
    proposals = List.copyOf(proposals);
    errors = List.copyOf(errors);
  }

  public boolean valid() {
    return errors.isEmpty();
  }
}
