package org.jobsite.content.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.Reads;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/**
 * Resolves a help article ref to its visible article through the cached reader (package §14.1 step
 * 1). The API calls it <em>before</em> sending {@link SubmitHelpFeedbackCommand}, outside any
 * transaction, so the CMS round trip never holds a pooled DB connection (arch review S-1); the
 * handler repeats the check inside the transaction, which is then a cache hit.
 */
public final class HelpArticleVerifier {

  private final ContentReader reader;

  public HelpArticleVerifier(ContentReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  /**
   * The canonical ref of the visible help article, else {@code CONTENT_HELP_ARTICLE_NOT_FOUND}
   * ({@code CONTENT_SOURCE_UNAVAILABLE} when the CMS is down with a cold cache).
   *
   * @param helpArticleRef the ref from the request
   * @param preferred the language looked up first ({@code null} = Arabic)
   */
  public Result<ContentRef> verify(String helpArticleRef, Language preferred) {
    Optional<ContentRef> ref = ContentRef.parse(helpArticleRef);
    if (ref.isEmpty()) {
      return Result.failure(ContentErrors.helpArticleNotFound());
    }
    Language first = preferred == null ? Language.AR : preferred;
    return Reads.guarded(() -> {
      for (Language l : LanguageFallbackPolicy.order(first)) {
        Optional<HelpArticle> article =
            reader.findHelp(ref.get(), l).filter(ContentVisibilityPolicy::isVisible);
        if (article.isPresent()) {
          return Result.success(article.get().ref());
        }
      }
      return Result.failure(ContentErrors.helpArticleNotFound());
    });
  }
}
