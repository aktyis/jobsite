package org.jobsite.documentlanguage.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.application.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** ListUploadPolicies (plan S1). */
public final class ListUploadPoliciesHandler
    implements QueryHandler<ListUploadPolicies, List<UploadPolicyView>> {

  private final DocumentLanguageDependencies deps;

  public ListUploadPoliciesHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<ListUploadPolicies> queryType() {
    return ListUploadPolicies.class;
  }

  @Override
  public Result<List<UploadPolicyView>> handle(ListUploadPolicies query) {
    return Result.success(
        deps.uploadPolicies().all().stream().map(DocumentLanguageMapping::view).toList());
  }
}
