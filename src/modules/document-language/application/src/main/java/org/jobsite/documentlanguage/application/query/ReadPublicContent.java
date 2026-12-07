package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** Bytes of a public-purpose document for a guest (package §10, §12). */
public record ReadPublicContent(DocumentId documentId) implements Query<StreamedContent> {

  public ReadPublicContent {
    Objects.requireNonNull(documentId, "documentId");
  }
}
