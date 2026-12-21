package org.jobsite.jobseekerprofile.infrastructure.adapter;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.port.ParsedResumeSource;

/** {@link ParsedResumeSource} over BC-09 {@link ParsedResumeReader} (G-XQ-05). */
public final class ParsedResumeReaderAdapter implements ParsedResumeSource {

  static final String UNAVAILABLE = "JOB_SEEKER_PROFILE_PARSED_RESUME_UNAVAILABLE";

  private final ParsedResumeReader reader;

  public ParsedResumeReaderAdapter(ParsedResumeReader reader) {
    this.reader = reader;
  }

  @Override
  public Result<List<ExtractedField>> findExtractedFields(UUID parsedResumeId) {
    try {
      return Result.success(
          reader.findExtractedFields(parsedResumeId).stream()
              .map(f ->
                  new ExtractedField(
                      f.fieldId(),
                      f.section(),
                      f.rawValue(),
                      f.normalizedValue(),
                      f.confidence(),
                      f.needsReview()))
              .toList());
    } catch (RuntimeException e) {
      return Result.failure(Error.unavailable(UNAVAILABLE, "Parsed resume not readable now."));
    }
  }
}
