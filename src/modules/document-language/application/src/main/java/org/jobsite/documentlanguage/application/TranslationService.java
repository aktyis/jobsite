package org.jobsite.documentlanguage.application;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.application.command.TranslateText;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.jobsite.documentlanguage.contracts.api.Translator;

/** {@link Translator} over the command bus (K-47 provider rule). */
final class TranslationService implements Translator {

  private final CommandBus commands;

  TranslationService(CommandBus commands) {
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  @Override
  public Result<TranslatedTextView> translate(String text, Language source, Language target) {
    return commands.send(new TranslateText(text, source, target));
  }
}
