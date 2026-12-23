package org.jobsite.content.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/** GetPolicyPage: requested language, else the other (INV-02); body sanitized (INV-06). */
public final class GetPolicyPageHandler
    implements NonTransactionalQueryHandler<GetPolicyPage, PolicyPageView> {

  private final ContentReader reader;
  private final ContentViews views;

  public GetPolicyPageHandler(ContentReader reader, ContentViews views) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<GetPolicyPage> queryType() {
    return GetPolicyPage.class;
  }

  @Override
  public Result<PolicyPageView> handle(GetPolicyPage q) {
    if (q.key() == null || q.lang() == null) {
      return Result.failure(ContentErrors.invalidQuery("key and lang are required"));
    }
    return Reads.guarded(() -> {
      for (Language l : LanguageFallbackPolicy.order(q.lang())) {
        Optional<PolicyPage> page = reader.findPolicyPage(q.key(), l);
        if (page.isPresent()) {
          return Result.success(views.policyPage(page.get()));
        }
      }
      return Result.failure(ContentErrors.notFound());
    });
  }
}
