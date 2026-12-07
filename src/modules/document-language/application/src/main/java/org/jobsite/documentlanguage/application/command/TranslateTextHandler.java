package org.jobsite.documentlanguage.application.command;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.application.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.EngineTranslation;
import org.jobsite.documentlanguage.domain.model.TranslatedText;

/**
 * TranslateText (plan S6; INV-BC03-09): only invalid input fails. When the engine has no
 * translation, fails or throws, the source text is returned tagged with its language and {@code
 * translated=false}.
 */
public final class TranslateTextHandler
    implements CommandHandler<TranslateText, TranslatedTextView> {

  public static final int MAX_CHARS = 20_000;

  private static final Logger LOG = System.getLogger(TranslateTextHandler.class.getName());

  private final DocumentLanguageDependencies deps;

  public TranslateTextHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<TranslateText> commandType() {
    return TranslateText.class;
  }

  @Override
  public Result<TranslatedTextView> handle(TranslateText command) {
    if (command.text().length() > MAX_CHARS) {
      return Result.failure(DocumentLanguageErrors.textTooLong(MAX_CHARS));
    }
    if (command.source() == command.target()) {
      return Result.failure(DocumentLanguageErrors.sameLanguage());
    }
    return Result.success(DocumentLanguageMapping.view(translate(command)));
  }

  private TranslatedText translate(TranslateText c) {
    try {
      Result<EngineTranslation> r =
          deps.translationEngine().translate(c.text(), c.source(), c.target());
      if (r.isSuccess() && r.value().translated()) {
        return TranslatedText.translation(r.value().text(), c.target());
      }
      if (r.isFailure()) {
        LOG.log(Level.INFO, "translation engine unavailable: {0}", r.error().code());
      }
    } catch (RuntimeException e) {
      LOG.log(Level.INFO, "translation engine failed: {0}", e.getClass().getName());
    }
    return TranslatedText.untranslated(c.text(), c.source(), c.target());
  }
}
