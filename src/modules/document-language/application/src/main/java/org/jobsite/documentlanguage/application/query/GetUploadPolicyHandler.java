package org.jobsite.documentlanguage.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.application.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** GetUploadPolicy (plan S1). */
public final class GetUploadPolicyHandler
    implements QueryHandler<GetUploadPolicy, UploadPolicyView> {

  private final DocumentLanguageDependencies deps;

  public GetUploadPolicyHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<GetUploadPolicy> queryType() {
    return GetUploadPolicy.class;
  }

  @Override
  public Result<UploadPolicyView> handle(GetUploadPolicy query) {
    return Result.success(
        DocumentLanguageMapping.view(
            deps.uploadPolicies().forPurpose(DocumentLanguageMapping.toDomain(query.purpose()))));
  }
}
