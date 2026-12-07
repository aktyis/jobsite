package org.jobsite.documentlanguage.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;

/** Extract raw text from a stored document (package §10, UC3). */
public record ExtractText(DocumentId documentId) implements Command<ExtractedTextView> {

  public ExtractText {
    Objects.requireNonNull(documentId, "documentId");
  }
}
