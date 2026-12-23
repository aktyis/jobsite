package org.jobsite.jobposting.contracts.api;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Posting reads for BC-09, BC-12, BC-13 and BC-15 (package §9.3). */
public interface JobPostingReader {

  /** The posting, or empty for an unknown ID. */
  Optional<JobPostingView> findById(JobPostingId id);

  /** Schema.org JSON-LD; only for ACTIVE + PUBLIC postings, else empty (US-37 AC3). */
  Optional<String> findSchemaOrgJsonLd(JobPostingId id);
}
