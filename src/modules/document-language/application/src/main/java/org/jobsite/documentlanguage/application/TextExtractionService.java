package org.jobsite.documentlanguage.application;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.application.command.ExtractText;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;

/** {@link TextExtractor} over the command bus (K-47 provider rule). */
final class TextExtractionService implements TextExtractor {

  private final CommandBus commands;

  TextExtractionService(CommandBus commands) {
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  @Override
  public Result<ExtractedTextView> extract(DocumentId id) {
    return commands.send(new ExtractText(id));
  }
}
