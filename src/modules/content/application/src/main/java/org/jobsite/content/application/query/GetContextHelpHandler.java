package org.jobsite.content.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/** GetContextHelp: per language (requested first) field help, then page help; else NOT_FOUND. */
public final class GetContextHelpHandler
    implements NonTransactionalQueryHandler<GetContextHelp, ContextHelpView> {

  private final ContentReader reader;
  private final ContentViews views;

  public GetContextHelpHandler(ContentReader reader, ContentViews views) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<GetContextHelp> queryType() {
    return GetContextHelp.class;
  }

  @Override
  public Result<ContextHelpView> handle(GetContextHelp q) {
    if (q.lang() == null || q.pageKey() == null || q.pageKey().isBlank()) {
      return Result.failure(ContentErrors.invalidQuery("pageKey and lang are required"));
    }
    Optional<String> field =
        q.fieldKey() == null || q.fieldKey().isBlank()
            ? Optional.empty()
            : Optional.of(q.fieldKey().strip());
    return Reads.guarded(() -> {
      for (Language l : LanguageFallbackPolicy.order(q.lang())) {
        if (field.isPresent()) {
          Optional<ContextHelp> f = reader.findContextHelp(q.pageKey(), field, l);
          if (f.isPresent()) {
            return Result.success(views.contextHelp(f.get()));
          }
        }
        Optional<ContextHelp> page = reader.findContextHelp(q.pageKey(), Optional.empty(), l);
        if (page.isPresent()) {
          return Result.success(views.contextHelp(page.get()));
        }
      }
      return Result.failure(ContentErrors.notFound());
    });
  }
}
