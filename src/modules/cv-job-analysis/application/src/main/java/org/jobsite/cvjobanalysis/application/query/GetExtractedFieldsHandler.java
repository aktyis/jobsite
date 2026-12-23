package org.jobsite.cvjobanalysis.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.domain.model.ExtractedField;
import org.jobsite.cvjobanalysis.domain.model.NormalizedSkill;
import org.jobsite.cvjobanalysis.domain.model.ParseStatus;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;

/** Read model of the extracted fields (ParsedResumeReader). */
public final class GetExtractedFieldsHandler
    implements QueryHandler<GetExtractedFields, List<ExtractedFieldView>> {

  private final ParsedResumeRepository parsedResumes;

  public GetExtractedFieldsHandler(ParsedResumeRepository parsedResumes) {
    this.parsedResumes = Objects.requireNonNull(parsedResumes, "parsedResumes");
  }

  @Override
  public Class<GetExtractedFields> queryType() {
    return GetExtractedFields.class;
  }

  @Override
  public Result<List<ExtractedFieldView>> handle(GetExtractedFields q) {
    ParsedResume p = parsedResumes.findById(q.parsedResumeId()).orElse(null);
    if (p == null || p.status() != ParseStatus.PARSED) {
      return Result.success(List.of());
    }
    return Result.success(
        p.extractedFields().stream().map(GetExtractedFieldsHandler::view).toList());
  }

  private static ExtractedFieldView view(ExtractedField f) {
    String code = f.normalizedValue() instanceof NormalizedSkill s ? s.code().value() : null;
    return new ExtractedFieldView(
        f.id().value(),
        f.section().name(),
        f.rawValue(),
        code,
        f.confidence().value(),
        f.needsReview());
  }
}
