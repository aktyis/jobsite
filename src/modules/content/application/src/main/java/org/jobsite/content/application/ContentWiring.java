package org.jobsite.content.application;

import java.util.Objects;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.content.application.command.HelpArticleVerifier;

/**
 * What {@link ContentApplicationModule#wire} builds: the handlers and the pre-transaction help
 * article check, both over the same cached reader.
 *
 * @param handlers the module's handlers
 * @param helpArticles the help article check the API runs before the feedback transaction
 */
public record ContentWiring(HandlerSet handlers, HelpArticleVerifier helpArticles) {

  /** Requires both parts. */
  public ContentWiring {
    Objects.requireNonNull(handlers, "handlers");
    Objects.requireNonNull(helpArticles, "helpArticles");
  }
}
