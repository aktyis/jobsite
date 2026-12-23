package org.jobsite.jobseekerprofile.acceptance.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.port.ParsedResumeSource;

/**
 * Fake of the {@link ParsedResumeSource} port (package §9.2, G-XQ-05): fields per {@code
 * parsedResumeId}, an empty list for an unknown id (like BC-09 {@code ParsedResumeReader}), every
 * call recorded. {@link #setUnavailable} makes it answer like the adapter does when BC-09 throws: a
 * Failure of kind UNAVAILABLE (Q-BC04-PL-06; the code is the adapter's, not asserted).
 */
public final class FakeParsedResumeSource implements ParsedResumeSource {

  private final Map<UUID, List<ExtractedField>> fields = new HashMap<>();
  private final List<UUID> calls = new ArrayList<>();
  private boolean unavailable;

  public synchronized void givenFields(UUID parsedResumeId, List<ExtractedField> value) {
    fields.put(parsedResumeId, List.copyOf(value));
  }

  public synchronized void setUnavailable(boolean value) {
    this.unavailable = value;
  }

  @Override
  public synchronized Result<List<ExtractedField>> findExtractedFields(UUID parsedResumeId) {
    calls.add(parsedResumeId);
    if (unavailable) {
      return Result.failure(
          Error.unavailable("CV_JOB_ANALYSIS_UNAVAILABLE", "parsed resume reader down (fake)"));
    }
    return Result.success(fields.getOrDefault(parsedResumeId, List.of()));
  }

  public synchronized List<UUID> calls() {
    return List.copyOf(calls);
  }
}
