package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;

/** Handles {@link GetUploadRulesQuery}. */
public final class GetUploadRulesHandler
    implements QueryHandler<GetUploadRulesQuery, UploadRulesDto> {

  private final DocumentStore documents;

  public GetUploadRulesHandler(DocumentStore documents) {
    this.documents = documents;
  }

  @Override
  public Class<GetUploadRulesQuery> queryType() {
    return GetUploadRulesQuery.class;
  }

  @Override
  public Result<UploadRulesDto> handle(GetUploadRulesQuery q) {
    return Result.success(
        new UploadRulesDto(
            documents.uploadRules(SeekerDocumentPurpose.CV),
            documents.uploadRules(SeekerDocumentPurpose.SUPPLEMENTARY)));
  }
}
