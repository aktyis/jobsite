package org.jobsite.jobseekerprofile.domain.port;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;

/** BC-09 parsed fields (G-XQ-05). */
public interface ParsedResumeSource {

  /** The fields of the parse; UNAVAILABLE when BC-09 cannot answer. */
  Result<List<ExtractedField>> findExtractedFields(UUID parsedResumeId);
}
