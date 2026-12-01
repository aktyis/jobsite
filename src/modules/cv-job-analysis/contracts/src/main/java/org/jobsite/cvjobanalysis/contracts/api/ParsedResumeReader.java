package org.jobsite.cvjobanalysis.contracts.api;

import java.util.List;
import java.util.UUID;

/**
 * Used by BC-04 Job Seeker Profile in its #10 handler to build pending suggestions (G-XQ-05, EM
 * §6). Read-only. Values never travel in events (INV-BC09-19).
 */
public interface ParsedResumeReader {

  /**
   * The extracted fields of a parse result.
   *
   * @param parsedResumeId the id received in #10
   * @return fields in ordinal order; empty for an unknown, purged or FAILED id (INV-BC09-25)
   */
  List<ExtractedFieldView> findExtractedFields(UUID parsedResumeId);
}
