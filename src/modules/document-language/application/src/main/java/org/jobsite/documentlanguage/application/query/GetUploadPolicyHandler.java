package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.command.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;

/** GetUploadPolicy (plan S1). */
public final class GetUploadPolicyHandler
    implements QueryHandler<GetUploadPolicy, UploadPolicyView> {

  private final UploadPolicyCatalog uploadPolicies;

  public GetUploadPolicyHandler(UploadPolicyCatalog uploadPolicies) {
    this.uploadPolicies = Objects.requireNonNull(uploadPolicies, "uploadPolicies");
  }

  @Override
  public Class<GetUploadPolicy> queryType() {
    return GetUploadPolicy.class;
  }

  @Override
  public Result<UploadPolicyView> handle(GetUploadPolicy query) {
    return Result.success(
        DocumentLanguageMapping.view(
            uploadPolicies.forPurpose(DocumentLanguageMapping.toDomain(query.purpose()))));
  }
}
