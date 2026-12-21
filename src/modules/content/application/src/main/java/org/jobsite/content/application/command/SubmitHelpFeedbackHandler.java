package org.jobsite.content.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.jobsite.content.domain.service.HelpFeedbackFactory;

/**
 * Package §14.1: the help article must be visible in some language ({@link HelpArticleVerifier}
 * over the cached read path); the factory checks the comment (INV-07); the anonymous row is saved
 * (INV-11). No events.
 */
public final class SubmitHelpFeedbackHandler
    implements CommandHandler<SubmitHelpFeedbackCommand, HelpFeedbackId> {

  private final HelpArticleVerifier verifier;
  private final HelpFeedbackRepository repository;
  private final HelpFeedbackFactory factory;

  public SubmitHelpFeedbackHandler(
      HelpArticleVerifier verifier,
      HelpFeedbackRepository repository,
      HelpFeedbackFactory factory) {
    this.verifier = Objects.requireNonNull(verifier, "verifier");
    this.repository = Objects.requireNonNull(repository, "repository");
    this.factory = Objects.requireNonNull(factory, "factory");
  }

  @Override
  public Class<SubmitHelpFeedbackCommand> commandType() {
    return SubmitHelpFeedbackCommand.class;
  }

  @Override
  public Result<HelpFeedbackId> handle(SubmitHelpFeedbackCommand c) {
    return verifier
        .verify(c.helpArticleRef(), c.commentLanguage())
        .flatMap(ref -> factory.create(ref, c.helpful(), c.comment(), c.commentLanguage()))
        .map(feedback -> {
          repository.save(feedback);
          return feedback.id();
        });
  }
}
