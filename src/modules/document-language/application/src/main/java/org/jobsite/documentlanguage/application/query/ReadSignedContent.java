package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Query;

/** Bytes of a document for the holder of a signed token (package §10; local HMAC adapter only). */
public record ReadSignedContent(String token) implements Query<StreamedContent> {

  public ReadSignedContent {
    Objects.requireNonNull(token, "token");
  }
}
