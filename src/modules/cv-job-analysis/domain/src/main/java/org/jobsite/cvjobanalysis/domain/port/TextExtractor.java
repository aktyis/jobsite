package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * Port to BC-03: text of a stored CV file. Unsupported file is a failure, outage is UNAVAILABLE.
 */
public interface TextExtractor {
  Result<ExtractedText> extract(DocumentId documentId);
}
