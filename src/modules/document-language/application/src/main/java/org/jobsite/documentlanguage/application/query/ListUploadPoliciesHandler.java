package org.jobsite.documentlanguage.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.command.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;

/** ListUploadPolicies (plan S1). */
public final class ListUploadPoliciesHandler
    implements QueryHandler<ListUploadPolicies, List<UploadPolicyView>> {

  private final UploadPolicyCatalog uploadPolicies;

  public ListUploadPoliciesHandler(UploadPolicyCatalog uploadPolicies) {
    this.uploadPolicies = Objects.requireNonNull(uploadPolicies, "uploadPolicies");
  }

  @Override
  public Class<ListUploadPolicies> queryType() {
    return ListUploadPolicies.class;
  }

  @Override
  public Result<List<UploadPolicyView>> handle(ListUploadPolicies query) {
    return Result.success(
        uploadPolicies.all().stream().map(DocumentLanguageMapping::view).toList());
  }
}
