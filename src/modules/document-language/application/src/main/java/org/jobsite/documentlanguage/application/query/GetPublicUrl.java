package org.jobsite.documentlanguage.application.query;

import java.net.URI;
import java.util.Objects;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** Stable public URL of a company logo / image (package §10; XR-18). */
public record GetPublicUrl(DocumentId documentId) implements Query<URI> {

  public GetPublicUrl {
    Objects.requireNonNull(documentId, "documentId");
  }
}
