package org.jobsite.documentlanguage.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;

/** Store a user's file (package §10, UC1). */
public record StoreDocument(StoreDocumentRequest request) implements Command<StoredDocumentView> {

  public StoreDocument {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(request.ownerType(), "ownerType");
    Objects.requireNonNull(request.ownerId(), "ownerId");
    Objects.requireNonNull(request.purpose(), "purpose");
    Objects.requireNonNull(request.content(), "content");
  }

  /** Hides the file name (INV-BC03-08). */
  @Override
  public String toString() {
    return "StoreDocument[purpose="
        + request.purpose()
        + ", ownerType="
        + request.ownerType()
        + "]";
  }
}
