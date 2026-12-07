package org.jobsite.documentlanguage.domain.service;

import java.time.Clock;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.model.StoredDocument;

/** Builds a new {@link StoredDocument} stamped with the clock's time (package §7). */
public final class StoredDocumentFactory {

  private StoredDocumentFactory() {}

  public static StoredDocument create(
      DocumentId id,
      OwnerRef owner,
      DocumentPurpose purpose,
      String filename,
      String detectedType,
      long size,
      String sha256,
      StorageKey key,
      Clock clock) {
    return StoredDocument.stored(
        id, owner, purpose, filename, detectedType, size, sha256, key, clock.instant());
  }
}
