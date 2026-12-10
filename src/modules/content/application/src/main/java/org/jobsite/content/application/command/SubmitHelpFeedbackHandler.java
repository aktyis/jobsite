package org.jobsite.content.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.Reads;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.jobsite.content.domain.service.HelpFeedbackFactory;

/**
 * Package §14.1: the help article must be visible in some language (cached read path); the factory
 * checks the comment (INV-07); the anonymous row is saved (INV-11). No events.
 */
public final class SubmitHelpFeedbackHandler
    implements CommandHandler<SubmitHelpFeedbackCommand, HelpFeedbackId> {

  private final ContentReader reader;
  private final HelpFeedbackRepository repository;
  private final HelpFeedbackFactory factory;

  public SubmitHelpFeedbackHandler(
      ContentReader reader, HelpFeedbackRepository repository, HelpFeedbackFactory factory) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.repository = Objects.requireNonNull(repository, "repository");
    this.factory = Objects.requireNonNull(factory, "factory");
  }

  @Override
  public Class<SubmitHelpFeedbackCommand> commandType() {
    return SubmitHelpFeedbackCommand.class;
  }

  @Override
  public Result<HelpFeedbackId> handle(SubmitHelpFeedbackCommand c) {
    Optional<ContentRef> ref = ContentRef.parse(c.helpArticleRef());
    if (ref.isEmpty()) {
      return Result.failure(ContentErrors.helpArticleNotFound());
    }
    Language first = c.commentLanguage() == null ? Language.AR : c.commentLanguage();
    return Reads.guarded(() -> {
      Optional<HelpArticle> article = Optional.empty();
      for (Language l : LanguageFallbackPolicy.order(first)) {
        article = reader.findHelp(ref.get(), l).filter(ContentVisibilityPolicy::isVisible);
        if (article.isPresent()) {
          break;
        }
      }
      if (article.isEmpty()) {
        return Result.failure(ContentErrors.helpArticleNotFound());
      }
      return factory
          .create(article.get().ref(), c.helpful(), c.comment(), c.commentLanguage())
          .map(feedback -> {
            repository.save(feedback);
            return feedback.id();
          });
    });
  }
}
