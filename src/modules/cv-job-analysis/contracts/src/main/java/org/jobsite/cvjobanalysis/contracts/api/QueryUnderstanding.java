package org.jobsite.cvjobanalysis.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Query expansion for BC-12 Job Discovery on every search (FR-61, US-21). Read-only, no DB writes.
 * Budget: BC-12 calls with a 500 ms timeout and degrades to the plain query (G-XQ-31).
 */
public interface QueryUnderstanding {

  /**
   * Expands a search query with synonyms and translations. Never throws for unavailable
   * dependencies; returns at least the EXACT term (INV-BC09-21).
   *
   * @param queryText the search text, non-blank and at most 200 characters after trim
   * @param language the language of the query
   * @return the expanded query; {@code degraded = true} if a dependency was skipped
   * @throws IllegalArgumentException for blank or too long input (caller bug; BC-12 validates
   *     first)
   */
  ExpandedQueryView expand(String queryText, Language language);
}
