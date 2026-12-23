package org.jobsite.documentlanguage.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;

/** Translate text between Arabic and English (package §10, UC3). */
public record TranslateText(String text, Language source, Language target)
    implements Command<TranslatedTextView> {

  public TranslateText {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(target, "target");
  }

  /** Hides the text (INV-BC03-08). */
  @Override
  public String toString() {
    return "TranslateText[source="
        + source
        + ", target="
        + target
        + ", length="
        + text.length()
        + "]";
  }
}
