package org.jobsite.jobseekerprofile.integration.support;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;

/** BC-09 {@code ParsedResumeReader} stub: fields per {@code parsedResumeId}, empty otherwise. */
public final class StubParsedResumeReader implements ParsedResumeReader {

  private final Map<UUID, List<ExtractedFieldView>> fields = new ConcurrentHashMap<>();

  public void givenFields(UUID parsedResumeId, List<ExtractedFieldView> value) {
    fields.put(parsedResumeId, List.copyOf(value));
  }

  @Override
  public List<ExtractedFieldView> findExtractedFields(UUID parsedResumeId) {
    return fields.getOrDefault(parsedResumeId, List.of());
  }
}
