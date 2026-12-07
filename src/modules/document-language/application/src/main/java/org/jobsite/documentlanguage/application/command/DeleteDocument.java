package org.jobsite.documentlanguage.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** Delete a document; idempotent (package §9.3, §10). */
public record DeleteDocument(DocumentId documentId) implements Command<Void> {

  public DeleteDocument {
    Objects.requireNonNull(documentId, "documentId");
  }
}
